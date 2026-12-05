import React, { useMemo, useRef, useState } from 'react';
import { Category, RecentItem, ShoppingItem } from '../types';
import { firebaseService } from '../services/firebaseService';
import { useLanguage } from '../i18n/LanguageContext';
import {
  Plus,
  Minus,
  Trash2,
  X,
  Search,
  Flame,
  SlidersHorizontal,
  Clock,
  Folder,
  Check,
  MessageSquare,
} from 'lucide-react';

interface StagedBatchItem {
  stagedId: string;
  title: string;
  categoryId: string;
  quantity: number;
  unit: string;
  note?: string;
  urgent?: boolean;
  estimatedPrice?: number;
  addedBy?: string;
  stagedAt: number;
}

type RightPaneEntry =
  | {
      kind: 'existing';
      id: string;
      key: string;
      title: string;
      categoryId: string;
      quantity: number;
      unit: string;
      note?: string;
      urgent?: boolean;
      actionAt: number;
    }
  | {
      kind: 'staged';
      key: string;
      stagedId: string;
      title: string;
      categoryId: string;
      quantity: number;
      unit: string;
      note?: string;
      urgent?: boolean;
      estimatedPrice?: number;
      actionAt: number;
    };

interface BatchAddModalProps {
  isOpen: boolean;
  onClose: () => void;
  items: ShoppingItem[];
  categories: Category[];
  recentItems: RecentItem[];
}

function formatActionDate(ts: number, locale: string): string {
  if (!ts) return '';
  const date = new Date(ts);
  const now = new Date();
  const isSameDay =
    date.getFullYear() === now.getFullYear() &&
    date.getMonth() === now.getMonth() &&
    date.getDate() === now.getDate();

  const loc = locale === 'uk' ? 'uk-UA' : locale === 'ru' ? 'ru-RU' : 'en-US';
  if (isSameDay) {
    return date.toLocaleTimeString(loc, {
      hour: '2-digit',
      minute: '2-digit',
      hour12: false,
    });
  }
  return date.toLocaleDateString(loc, {
    day: '2-digit',
    month: '2-digit',
  });
}

export const BatchAddModal: React.FC<BatchAddModalProps> = ({
  isOpen,
  onClose,
  items,
  categories,
  recentItems,
}) => {
  const { t, getCategoryName, getUnitName, locale } = useLanguage();

  const [stagedItems, setStagedItems] = useState<StagedBatchItem[]>([]);
  const [existingNotesDraft, setExistingNotesDraft] = useState<Record<string, string>>({});
  const [openNoteKeys, setOpenNoteKeys] = useState<Set<string>>(new Set());
  const [isSaving, setIsSaving] = useState(false);

  // Split pane searches & grouping toggles
  const [leftSearch, setLeftSearch] = useState('');
  const [rightSearch, setRightSearch] = useState('');
  const [leftViewMode, setLeftViewMode] = useState<'date' | 'grouped'>('date');
  const [rightViewMode, setRightViewMode] = useState<'date' | 'grouped'>('date');

  // Inline Quick Add New Item state
  const [newTitle, setNewTitle] = useState('');
  const [newCategoryId, setNewCategoryId] = useState(categories[0]?.id || 'cat_produce');
  const [newQuantity, setNewQuantity] = useState(1);
  const [newUnit, setNewUnit] = useState('pcs');
  const [newNote, setNewNote] = useState('');
  const [newUrgent, setNewUrgent] = useState(false);
  const [newPrice, setNewPrice] = useState('');
  const [newAddedBy, setNewAddedBy] = useState('Me');
  const [isDetailsExpanded, setIsDetailsExpanded] = useState(false);
  const newTitleInputRef = useRef<HTMLInputElement>(null);

  const categoryMap = useMemo(() => {
    const map = new Map<string, Category>();
    categories.forEach((c) => map.set(c.id, c));
    return map;
  }, [categories]);

  const fallbackCategory: Category = useMemo(
    () => ({
      id: 'cat_other',
      name: t.categoryNames['cat_other'] || 'Other',
      icon: '📦',
      color: '#737373',
      bgLight: '#fafafa',
      order: 999,
    }),
    [t]
  );

  // Current "To Buy" items from live state
  const existingPendingItems = useMemo(
    () => items.filter((i) => !i.completed && !i.cancelled),
    [items]
  );

  // Normalized titles currently in the right pane (existing pending + staged virtual items)
  const rightTitleSet = useMemo(() => {
    const set = new Set<string>();
    existingPendingItems.forEach((i) => {
      const key = i.title.trim().toLowerCase();
      if (key) set.add(key);
    });
    stagedItems.forEach((s) => {
      const key = s.title.trim().toLowerCase();
      if (key) set.add(key);
    });
    return set;
  }, [existingPendingItems, stagedItems]);

  // Left list: all known items (matching quick-add dropdown) MINUS items already on the right
  const leftItems = useMemo(() => {
    const deduped = new Map<string, RecentItem>();
    recentItems.forEach((r) => {
      const key = r.title.trim().toLowerCase();
      if (!key || rightTitleSet.has(key)) return;
      const prev = deduped.get(key);
      if (!prev || (r.lastUsedAt || 0) > (prev.lastUsedAt || 0)) {
        deduped.set(key, r);
      }
    });

    const q = leftSearch.trim().toLowerCase();
    return Array.from(deduped.values())
      .filter((r) => {
        if (!q) return true;
        const catName = getCategoryName(categoryMap.get(r.categoryId)).toLowerCase();
        return r.title.toLowerCase().includes(q) || catName.includes(q);
      })
      .sort((a, b) => (b.lastUsedAt || 0) - (a.lastUsedAt || 0));
  }, [recentItems, rightTitleSet, leftSearch, categoryMap, getCategoryName]);

  const leftGrouped = useMemo(() => {
    const groups: { category: Category; items: RecentItem[] }[] = [];
    categories.forEach((cat) => {
      const catItems = leftItems.filter((i) => i.categoryId === cat.id);
      if (catItems.length > 0) {
        groups.push({ category: cat, items: catItems });
      }
    });
    const knownCatIds = new Set(categories.map((c) => c.id));
    const uncategorized = leftItems.filter((i) => !knownCatIds.has(i.categoryId));
    if (uncategorized.length > 0) {
      groups.push({ category: fallbackCategory, items: uncategorized });
    }
    return groups;
  }, [categories, leftItems, fallbackCategory]);

  // Right list: current "To Buy" + newly staged items, sorted by last action date descending
  const rightItems = useMemo(() => {
    const combined: RightPaneEntry[] = [
      ...stagedItems.map((s) => ({
        kind: 'staged' as const,
        key: s.stagedId,
        stagedId: s.stagedId,
        title: s.title,
        categoryId: s.categoryId,
        quantity: s.quantity,
        unit: s.unit,
        note: s.note,
        urgent: s.urgent,
        estimatedPrice: s.estimatedPrice,
        actionAt: s.stagedAt,
      })),
      ...existingPendingItems.map((item) => {
        const draftNote =
          item.id in existingNotesDraft ? existingNotesDraft[item.id] : item.note;
        return {
          kind: 'existing' as const,
          id: item.id,
          key: `existing_${item.id}`,
          title: item.title,
          categoryId: item.categoryId,
          quantity: item.quantity,
          unit: item.unit,
          note: draftNote,
          urgent: item.urgent,
          actionAt: Math.max(
            item.completedAt || 0,
            item.cancelledAt || 0,
            item.createdAt || 0
          ),
        };
      }),
    ];

    const q = rightSearch.trim().toLowerCase();
    return combined
      .filter((entry) => {
        if (!q) return true;
        const catName = getCategoryName(categoryMap.get(entry.categoryId)).toLowerCase();
        return (
          entry.title.toLowerCase().includes(q) ||
          (entry.note || '').toLowerCase().includes(q) ||
          catName.includes(q)
        );
      })
      .sort((a, b) => b.actionAt - a.actionAt);
  }, [stagedItems, existingPendingItems, existingNotesDraft, rightSearch, categoryMap, getCategoryName]);

  const rightGrouped = useMemo(() => {
    const groups: { category: Category; items: RightPaneEntry[] }[] = [];
    categories.forEach((cat) => {
      const catItems = rightItems.filter((i) => i.categoryId === cat.id);
      if (catItems.length > 0) {
        groups.push({ category: cat, items: catItems });
      }
    });
    const knownCatIds = new Set(categories.map((c) => c.id));
    const uncategorized = rightItems.filter((i) => !knownCatIds.has(i.categoryId));
    if (uncategorized.length > 0) {
      groups.push({ category: fallbackCategory, items: uncategorized });
    }
    return groups;
  }, [categories, rightItems, fallbackCategory]);

  if (!isOpen) return null;

  const handleStageFromLeft = (recent: RecentItem) => {
    const now = Date.now();
    setStagedItems((prev) => [
      {
        stagedId: `staged_${now}_${Math.random().toString(36).slice(2, 7)}`,
        title: recent.title.trim(),
        categoryId: recent.categoryId || categories[0]?.id || 'cat_produce',
        quantity: recent.quantity || 1,
        unit: recent.unit || 'pcs',
        urgent: false,
        addedBy: newAddedBy,
        stagedAt: now,
      },
      ...prev,
    ]);
  };

  const handleStageNewItem = (e: React.FormEvent) => {
    e.preventDefault();
    const clean = newTitle.trim();
    if (!clean) return;
    const now = Date.now();
    setStagedItems((prev) => [
      {
        stagedId: `staged_${now}_${Math.random().toString(36).slice(2, 7)}`,
        title: clean,
        categoryId: newCategoryId,
        quantity: Math.max(1, Number(newQuantity) || 1),
        unit: newUnit,
        note: newNote.trim() || undefined,
        urgent: newUrgent,
        estimatedPrice: newPrice ? parseFloat(newPrice) : undefined,
        addedBy: newAddedBy,
        stagedAt: now,
      },
      ...prev,
    ]);
    setNewTitle('');
    setNewNote('');
    setNewPrice('');
    setNewUrgent(false);
    setNewQuantity(1);
    newTitleInputRef.current?.focus();
  };

  const handleUnstageItem = (stagedId: string) => {
    setStagedItems((prev) => prev.filter((s) => s.stagedId !== stagedId));
  };

  const handleAdjustStagedQty = (stagedId: string, delta: number) => {
    setStagedItems((prev) =>
      prev.map((s) =>
        s.stagedId === stagedId ? { ...s, quantity: Math.max(1, s.quantity + delta) } : s
      )
    );
  };

  const handleUpdateNote = (entry: RightPaneEntry, value: string) => {
    if (entry.kind === 'staged') {
      setStagedItems((prev) =>
        prev.map((s) =>
          s.stagedId === entry.stagedId ? { ...s, note: value } : s
        )
      );
    } else {
      setExistingNotesDraft((prev) => ({
        ...prev,
        [entry.id]: value,
      }));
    }
  };

  const toggleNoteEditor = (key: string) => {
    setOpenNoteKeys((prev) => {
      const next = new Set(prev);
      if (next.has(key)) next.delete(key);
      else next.add(key);
      return next;
    });
  };

  const closeNoteEditor = (entry: RightPaneEntry) => {
    if (entry.kind === 'staged') {
      setStagedItems((prev) =>
        prev.map((s) =>
          s.stagedId === entry.stagedId
            ? { ...s, note: s.note?.trim() || undefined }
            : s
        )
      );
    }
    setOpenNoteKeys((prev) => {
      const next = new Set(prev);
      next.delete(entry.key);
      return next;
    });
  };

  const dirtyExistingUpdates = Object.entries(existingNotesDraft)
    .map(([id, draft]) => {
      const orig = existingPendingItems.find((i) => i.id === id);
      if (!orig) return null;
      const normalizedDraft = draft.trim() || undefined;
      const normalizedOrig = orig.note?.trim() || undefined;
      if (normalizedDraft === normalizedOrig) return null;
      return { id, note: normalizedDraft };
    })
    .filter((x): x is { id: string; note: string | undefined } => x !== null);

  const hasPendingChanges = stagedItems.length > 0 || dirtyExistingUpdates.length > 0;

  const handleSaveBatch = async () => {
    if (!hasPendingChanges || isSaving) return;
    setIsSaving(true);
    try {
      if (stagedItems.length > 0) {
        // Preserve staging order (oldest staged first so newest ends up at top after sort)
        const ordered = [...stagedItems].reverse().map((s) => ({
          title: s.title,
          categoryId: s.categoryId,
          quantity: s.quantity,
          unit: s.unit,
          note: s.note?.trim() || undefined,
          urgent: Boolean(s.urgent),
          estimatedPrice: s.estimatedPrice,
          addedBy: s.addedBy,
          completed: false,
        }));
        await firebaseService.addItemsBatch(ordered);
      }

      if (dirtyExistingUpdates.length > 0) {
        await Promise.all(
          dirtyExistingUpdates.map((u) =>
            firebaseService.updateItem(u.id, { note: u.note })
          )
        );
      }

      setStagedItems([]);
      setExistingNotesDraft({});
      setOpenNoteKeys(new Set());
      onClose();
    } catch (err) {
      console.error('Failed to save batch items:', err);
    } finally {
      setIsSaving(false);
    }
  };

  const handleClose = () => {
    if (isSaving) return;
    setStagedItems([]);
    setExistingNotesDraft({});
    setOpenNoteKeys(new Set());
    onClose();
  };

  const renderLeftRow = (recent: RecentItem, showCategoryIcon: boolean) => {
    const cat = categoryMap.get(recent.categoryId);
    return (
      <div
        key={recent.title.trim().toLowerCase()}
        onClick={() => handleStageFromLeft(recent)}
        className="flex items-center justify-between gap-2 px-3.5 py-2.5 hover:bg-neutral-50 cursor-pointer transition-colors group"
      >
        <div className="flex items-center gap-2.5 min-w-0 flex-1">
          {showCategoryIcon && (
            <span className="text-sm shrink-0">{cat?.icon || '📦'}</span>
          )}
          <div className="min-w-0 flex-1">
            <div className="flex items-baseline gap-2">
              <span className="text-sm font-medium text-neutral-900 truncate">
                {recent.title}
              </span>
              {(recent.quantity > 1 || recent.unit !== 'pcs') && (
                <span className="text-xs text-neutral-500 tabular-nums shrink-0">
                  {recent.quantity} {getUnitName(recent.unit)}
                </span>
              )}
            </div>
            <div className="flex items-center gap-1.5 text-[11px] text-neutral-400 tabular-nums">
              {cat && <span>{getCategoryName(cat)}</span>}
              {cat && recent.lastUsedAt > 0 && <span aria-hidden="true">·</span>}
              {recent.lastUsedAt > 0 && (
                <span>{formatActionDate(recent.lastUsedAt, locale)}</span>
              )}
            </div>
          </div>
        </div>

        <button
          type="button"
          onClick={(e) => {
            e.stopPropagation();
            handleStageFromLeft(recent);
          }}
          aria-label={`Add ${recent.title}`}
          className="w-7 h-7 rounded-lg border border-emerald-200 bg-emerald-50 text-emerald-700 group-hover:bg-emerald-600 group-hover:text-white group-hover:border-emerald-600 flex items-center justify-center shrink-0 transition-colors"
        >
          <Plus className="w-4 h-4" />
        </button>
      </div>
    );
  };

  const renderRightRow = (entry: RightPaneEntry, showCategoryIcon: boolean) => {
    const cat = categoryMap.get(entry.categoryId);
    const isStaged = entry.kind === 'staged';
    const isNoteOpen = openNoteKeys.has(entry.key);
    const hasNote = Boolean(entry.note && entry.note.trim().length > 0);
    return (
      <div
        key={entry.key}
        className={`px-3.5 py-2.5 transition-colors space-y-1.5 ${
          isStaged ? 'bg-emerald-50/55 hover:bg-emerald-50/85' : 'bg-white'
        }`}
      >
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2.5 min-w-0 flex-1">
            {showCategoryIcon && (
              <span className="text-sm shrink-0">{cat?.icon || '📦'}</span>
            )}
            <div className="min-w-0 flex-1">
              <div className="flex items-baseline gap-2 flex-wrap">
                <span
                  className={`text-sm truncate ${
                    isStaged ? 'font-semibold text-neutral-900' : 'font-medium text-neutral-700'
                  }`}
                >
                  {entry.title}
                </span>
                {entry.urgent && (
                  <span className="inline-flex items-center gap-0.5 text-[11px] font-semibold text-rose-600 shrink-0">
                    <Flame className="w-3 h-3" />
                  </span>
                )}
                <span
                  className={`text-[11px] font-medium shrink-0 ${
                    isStaged ? 'text-emerald-700' : 'text-neutral-400'
                  }`}
                >
                  · {isStaged ? t.batchNewBadge : t.batchExistingBadge}
                </span>
              </div>

              <div className="flex items-center gap-1.5 text-[11px] text-neutral-400 tabular-nums flex-wrap">
                {(entry.quantity > 1 || entry.unit !== 'pcs') && (
                  <span className="text-neutral-600 font-medium">
                    {entry.quantity} {getUnitName(entry.unit)}
                  </span>
                )}
                {cat && (
                  <>
                    {(entry.quantity > 1 || entry.unit !== 'pcs') && (
                      <span aria-hidden="true">·</span>
                    )}
                    <span>{getCategoryName(cat)}</span>
                  </>
                )}
                {hasNote && !isNoteOpen && (
                  <>
                    <span aria-hidden="true">·</span>
                    <button
                      type="button"
                      onClick={() => toggleNoteEditor(entry.key)}
                      className="text-neutral-600 hover:text-neutral-900 underline decoration-dotted underline-offset-2 truncate max-w-[180px]"
                      title={t.noteLabel}
                    >
                      {entry.note}
                    </button>
                  </>
                )}
                {entry.actionAt > 0 && (
                  <>
                    <span aria-hidden="true">·</span>
                    <span>{formatActionDate(entry.actionAt, locale)}</span>
                  </>
                )}
              </div>
            </div>
          </div>

          <div className="flex items-center gap-1 shrink-0">
            <button
              type="button"
              onClick={() => toggleNoteEditor(entry.key)}
              title={t.noteLabel}
              aria-label={t.noteLabel}
              className={`w-7 h-7 rounded-lg border flex items-center justify-center transition-colors ${
                isNoteOpen || hasNote
                  ? 'border-amber-200 bg-amber-50 text-amber-700 hover:bg-amber-100'
                  : 'border-neutral-200 bg-white text-neutral-400 hover:text-neutral-700 hover:bg-neutral-50'
              }`}
            >
              <MessageSquare className="w-3.5 h-3.5" />
            </button>

            {isStaged ? (
              <>
                <div className="inline-flex items-center rounded-md border border-neutral-200 bg-white text-xs tabular-nums">
                  <button
                    type="button"
                    onClick={() => handleAdjustStagedQty(entry.stagedId, -1)}
                    className="px-1.5 py-1 text-neutral-500 hover:text-neutral-900"
                    aria-label="Decrease quantity"
                  >
                    <Minus className="w-3 h-3" />
                  </button>
                  <span className="px-1 font-medium text-neutral-800">{entry.quantity}</span>
                  <button
                    type="button"
                    onClick={() => handleAdjustStagedQty(entry.stagedId, 1)}
                    className="px-1.5 py-1 text-neutral-500 hover:text-neutral-900"
                    aria-label="Increase quantity"
                  >
                    <Plus className="w-3 h-3" />
                  </button>
                </div>

                <button
                  type="button"
                  onClick={() => handleUnstageItem(entry.stagedId)}
                  aria-label={`Remove ${entry.title}`}
                  className="w-7 h-7 rounded-lg border border-rose-200 bg-white text-rose-600 hover:bg-rose-600 hover:text-white flex items-center justify-center transition-colors"
                >
                  <Trash2 className="w-3.5 h-3.5" />
                </button>
              </>
            ) : (
              <span className="w-6 h-7 flex items-center justify-center text-neutral-300 shrink-0">
                <Check className="w-3.5 h-3.5" />
              </span>
            )}
          </div>
        </div>

        {isNoteOpen && (
          <div className="flex items-center gap-1.5 pl-0 sm:pl-6">
            <input
              type="text"
              autoFocus
              value={entry.note || ''}
              onChange={(e) => handleUpdateNote(entry, e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' || e.key === 'Escape') {
                  e.preventDefault();
                  closeNoteEditor(entry);
                }
              }}
              placeholder={t.notePlaceholder}
              className="flex-1 px-2.5 py-1 rounded-md bg-white border border-neutral-300 text-xs text-neutral-900 placeholder-neutral-400 focus:outline-none focus:border-neutral-500"
            />
            <button
              type="button"
              onClick={() => closeNoteEditor(entry)}
              className="px-2 py-1 rounded-md bg-neutral-900 text-white text-[11px] font-medium hover:bg-neutral-800 transition-colors"
              aria-label="Done"
            >
              <Check className="w-3 h-3" />
            </button>
          </div>
        )}
      </div>
    );
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-2 sm:p-4 bg-neutral-950/40 backdrop-blur-xs">
      <div className="bg-white rounded-xl max-w-6xl w-full h-[90vh] flex flex-col shadow-xl border border-neutral-200 overflow-hidden">
        {/* Modal Header */}
        <div className="px-5 py-3.5 border-b border-neutral-200 flex items-start justify-between gap-4 shrink-0">
          <div>
            <h2 className="text-base font-semibold text-neutral-900">{t.batchModalTitle}</h2>
            <p className="text-xs text-neutral-500 mt-0.5">{t.batchModalSubtitle}</p>
          </div>
          <button
            type="button"
            onClick={handleClose}
            className="p-1.5 rounded-lg text-neutral-400 hover:text-neutral-700 hover:bg-neutral-100 transition-colors"
            aria-label={t.closeBtn}
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {/* Inline Quick-Add New Item Form */}
        <form
          onSubmit={handleStageNewItem}
          className="px-5 py-3 border-b border-neutral-200 bg-neutral-50/70 space-y-2 shrink-0"
        >
          <div className="flex flex-col sm:flex-row items-stretch sm:items-center gap-2">
            <input
              ref={newTitleInputRef}
              type="text"
              placeholder={t.quickAddPlaceholder}
              value={newTitle}
              onChange={(e) => setNewTitle(e.target.value)}
              className="flex-1 px-3 py-2 rounded-lg bg-white border border-neutral-200 text-sm text-neutral-900 placeholder-neutral-400 focus:outline-none focus:border-neutral-400"
            />

            <div className="flex items-center gap-1.5 flex-wrap sm:flex-nowrap">
              <select
                value={newCategoryId}
                onChange={(e) => setNewCategoryId(e.target.value)}
                className="px-2.5 py-2 rounded-lg bg-white border border-neutral-200 text-neutral-700 text-xs font-medium focus:outline-none focus:border-neutral-400 cursor-pointer"
              >
                {categories.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.icon} {getCategoryName(c)}
                  </option>
                ))}
              </select>

              <input
                type="number"
                min="1"
                max="999"
                value={newQuantity}
                onChange={(e) => setNewQuantity(Math.max(1, parseInt(e.target.value) || 1))}
                className="w-14 px-2 py-2 rounded-lg bg-white border border-neutral-200 text-neutral-800 text-xs font-semibold text-center tabular-nums focus:outline-none focus:border-neutral-400"
              />

              <select
                value={newUnit}
                onChange={(e) => setNewUnit(e.target.value)}
                className="px-2 py-2 rounded-lg bg-white border border-neutral-200 text-neutral-700 text-xs font-medium focus:outline-none focus:border-neutral-400 cursor-pointer"
              >
                {Object.keys(t.units).map((u) => (
                  <option key={u} value={u}>
                    {t.units[u]}
                  </option>
                ))}
              </select>

              <button
                type="button"
                onClick={() => setNewUrgent(!newUrgent)}
                className={`p-2 rounded-lg border transition-colors ${
                  newUrgent
                    ? 'bg-rose-50 border-rose-200 text-rose-600'
                    : 'bg-white border-neutral-200 text-neutral-400 hover:text-neutral-600'
                }`}
                title={t.urgentLabel}
              >
                <Flame className="w-4 h-4" />
              </button>

              <button
                type="button"
                onClick={() => setIsDetailsExpanded(!isDetailsExpanded)}
                className={`p-2 rounded-lg border transition-colors ${
                  isDetailsExpanded
                    ? 'bg-neutral-900 border-neutral-900 text-white'
                    : 'bg-white border-neutral-200 text-neutral-500 hover:text-neutral-800'
                }`}
                title={t.moreDetailsBtn}
              >
                <SlidersHorizontal className="w-4 h-4" />
              </button>

              <button
                type="submit"
                disabled={!newTitle.trim()}
                className="flex items-center justify-center gap-1.5 px-3.5 py-2 rounded-lg bg-neutral-900 hover:bg-neutral-800 disabled:opacity-40 disabled:cursor-not-allowed text-white font-medium text-xs transition-colors whitespace-nowrap"
              >
                <Plus className="w-3.5 h-3.5" />
                <span>{t.batchAddNewBtn}</span>
              </button>
            </div>
          </div>

          {isDetailsExpanded && (
            <div className="pt-2 grid grid-cols-1 sm:grid-cols-3 gap-2">
              <input
                type="text"
                placeholder={t.notePlaceholder}
                value={newNote}
                onChange={(e) => setNewNote(e.target.value)}
                className="w-full px-2.5 py-1.5 rounded-lg bg-white border border-neutral-200 text-xs focus:outline-none focus:border-neutral-400"
              />
              <input
                type="number"
                step="0.01"
                min="0"
                placeholder={`${t.estPriceLabel}: 0.00`}
                value={newPrice}
                onChange={(e) => setNewPrice(e.target.value)}
                className="w-full px-2.5 py-1.5 rounded-lg bg-white border border-neutral-200 text-xs tabular-nums focus:outline-none focus:border-neutral-400"
              />
              <select
                value={newAddedBy}
                onChange={(e) => setNewAddedBy(e.target.value)}
                className="w-full px-2.5 py-1.5 rounded-lg bg-white border border-neutral-200 text-xs focus:outline-none focus:border-neutral-400"
              >
                {Object.keys(t.members).map((m) => (
                  <option key={m} value={m}>
                    {t.members[m]}
                  </option>
                ))}
              </select>
            </div>
          )}
        </form>

        {/* Split Dual-Pane Area */}
        <div className="flex-1 min-h-0 grid grid-cols-1 lg:grid-cols-2 divide-y lg:divide-y-0 lg:divide-x divide-neutral-200 overflow-hidden">
          {/* LEFT PANE: All past items not in right pane */}
          <div className="flex flex-col min-h-0 overflow-hidden">
            <div className="px-4 py-2.5 border-b border-neutral-100 bg-white flex flex-wrap items-center justify-between gap-2 shrink-0">
              <span className="text-xs font-semibold text-neutral-800 tabular-nums">
                {t.batchLeftTitle(leftItems.length)}
              </span>

              <div className="flex items-center gap-1.5">
                <div className="relative">
                  <Search className="w-3 h-3 absolute left-2.5 top-2 text-neutral-400" />
                  <input
                    type="text"
                    placeholder={t.batchSearchPlaceholder}
                    value={leftSearch}
                    onChange={(e) => setLeftSearch(e.target.value)}
                    className="w-36 sm:w-40 pl-7 pr-6 py-1 rounded-md bg-neutral-50 border border-neutral-200 text-xs focus:outline-none focus:border-neutral-400"
                  />
                  {leftSearch && (
                    <button
                      type="button"
                      onClick={() => setLeftSearch('')}
                      className="absolute right-1.5 top-1.5 text-neutral-400 hover:text-neutral-700"
                    >
                      <X className="w-3 h-3" />
                    </button>
                  )}
                </div>

                <button
                  type="button"
                  onClick={() =>
                    setLeftViewMode(leftViewMode === 'date' ? 'grouped' : 'date')
                  }
                  className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-md border text-xs font-medium whitespace-nowrap transition-colors ${
                    leftViewMode === 'grouped'
                      ? 'bg-neutral-900 border-neutral-900 text-white'
                      : 'bg-white border-neutral-200 text-neutral-600 hover:bg-neutral-50'
                  }`}
                >
                  {leftViewMode === 'grouped' ? (
                    <>
                      <Folder className="w-3 h-3" />
                      <span>{t.batchGroupByCategory}</span>
                    </>
                  ) : (
                    <>
                      <Clock className="w-3 h-3" />
                      <span>{t.batchSortByDate}</span>
                    </>
                  )}
                </button>
              </div>
            </div>

            <div className="flex-1 overflow-y-auto min-h-0">
              {leftItems.length === 0 ? (
                <div className="p-8 text-center text-xs text-neutral-400">
                  {t.batchNoLeftItems}
                </div>
              ) : leftViewMode === 'date' ? (
                <div className="divide-y divide-neutral-100">
                  {leftItems.map((recent) => renderLeftRow(recent, true))}
                </div>
              ) : (
                <div className="divide-y divide-neutral-200">
                  {leftGrouped.map(({ category, items: catItems }) => (
                    <div key={category.id}>
                      <div className="sticky top-0 z-10 px-3.5 py-1.5 bg-neutral-50/95 backdrop-blur-xs border-b border-neutral-100 flex items-center justify-between text-[11px] font-semibold uppercase tracking-wider text-neutral-500">
                        <span className="flex items-center gap-1.5">
                          <span>{category.icon}</span>
                          <span>{getCategoryName(category)}</span>
                        </span>
                        <span className="tabular-nums text-neutral-400">{catItems.length}</span>
                      </div>
                      <div className="divide-y divide-neutral-100">
                        {catItems.map((recent) => renderLeftRow(recent, false))}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>

          {/* RIGHT PANE: Current "To Buy" + Virtual Staged Additions */}
          <div className="flex flex-col min-h-0 overflow-hidden">
            <div className="px-4 py-2.5 border-b border-neutral-100 bg-white flex flex-wrap items-center justify-between gap-2 shrink-0">
              <span className="text-xs font-semibold text-neutral-800 tabular-nums">
                {t.batchRightTitle(rightItems.length)}
              </span>

              <div className="flex items-center gap-1.5">
                <div className="relative">
                  <Search className="w-3 h-3 absolute left-2.5 top-2 text-neutral-400" />
                  <input
                    type="text"
                    placeholder={t.batchSearchPlaceholder}
                    value={rightSearch}
                    onChange={(e) => setRightSearch(e.target.value)}
                    className="w-36 sm:w-40 pl-7 pr-6 py-1 rounded-md bg-neutral-50 border border-neutral-200 text-xs focus:outline-none focus:border-neutral-400"
                  />
                  {rightSearch && (
                    <button
                      type="button"
                      onClick={() => setRightSearch('')}
                      className="absolute right-1.5 top-1.5 text-neutral-400 hover:text-neutral-700"
                    >
                      <X className="w-3 h-3" />
                    </button>
                  )}
                </div>

                <button
                  type="button"
                  onClick={() =>
                    setRightViewMode(rightViewMode === 'date' ? 'grouped' : 'date')
                  }
                  className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-md border text-xs font-medium whitespace-nowrap transition-colors ${
                    rightViewMode === 'grouped'
                      ? 'bg-neutral-900 border-neutral-900 text-white'
                      : 'bg-white border-neutral-200 text-neutral-600 hover:bg-neutral-50'
                  }`}
                >
                  {rightViewMode === 'grouped' ? (
                    <>
                      <Folder className="w-3 h-3" />
                      <span>{t.batchGroupByCategory}</span>
                    </>
                  ) : (
                    <>
                      <Clock className="w-3 h-3" />
                      <span>{t.batchSortByDate}</span>
                    </>
                  )}
                </button>
              </div>
            </div>

            <div className="flex-1 overflow-y-auto min-h-0">
              {rightItems.length === 0 ? (
                <div className="p-8 text-center text-xs text-neutral-400">
                  {t.batchEmptyRight}
                </div>
              ) : rightViewMode === 'date' ? (
                <div className="divide-y divide-neutral-100">
                  {rightItems.map((entry) => renderRightRow(entry, true))}
                </div>
              ) : (
                <div className="divide-y divide-neutral-200">
                  {rightGrouped.map(({ category, items: catItems }) => (
                    <div key={category.id}>
                      <div className="sticky top-0 z-10 px-3.5 py-1.5 bg-neutral-50/95 backdrop-blur-xs border-b border-neutral-100 flex items-center justify-between text-[11px] font-semibold uppercase tracking-wider text-neutral-500">
                        <span className="flex items-center gap-1.5">
                          <span>{category.icon}</span>
                          <span>{getCategoryName(category)}</span>
                        </span>
                        <span className="tabular-nums text-neutral-400">{catItems.length}</span>
                      </div>
                      <div className="divide-y divide-neutral-100">
                        {catItems.map((entry) => renderRightRow(entry, false))}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>
        </div>

        {/* Footer */}
        <div className="px-5 py-3 border-t border-neutral-200 bg-neutral-50/70 flex flex-col sm:flex-row sm:items-center justify-between gap-3 shrink-0">
          <p className="text-xs text-neutral-500 tabular-nums">
            {t.batchFooterHint(stagedItems.length)}
          </p>

          <div className="flex items-center justify-end gap-2 shrink-0">
            <button
              type="button"
              onClick={handleClose}
              disabled={isSaving}
              className="px-4 py-2 rounded-lg text-neutral-600 hover:bg-neutral-200/60 text-xs font-medium transition-colors whitespace-nowrap"
            >
              {t.cancelBtn}
            </button>
            <button
              type="button"
              onClick={handleSaveBatch}
              disabled={!hasPendingChanges || isSaving}
              className="px-4 py-2 rounded-lg bg-emerald-600 hover:bg-emerald-700 disabled:opacity-45 disabled:cursor-not-allowed text-white text-xs font-medium transition-colors whitespace-nowrap tabular-nums"
            >
              {isSaving
                ? t.batchSavingBtn
                : stagedItems.length > 0
                  ? t.batchSaveBtn(stagedItems.length)
                  : t.saveChangesBtn}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
