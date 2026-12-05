import React, { useMemo, useState } from 'react';
import { WeekendTemplate, WeekendTemplateItem, Category, ShoppingItem } from '../types';
import { firebaseService } from '../services/firebaseService';
import { useLanguage } from '../i18n/LanguageContext';
import {
  Plus,
  Trash2,
  X,
  CheckCircle2,
  ArrowLeft,
  Edit3,
  Flame,
} from 'lucide-react';
import confetti from 'canvas-confetti';

interface WeekendTemplateMasterProps {
  templates: WeekendTemplate[];
  categories: Category[];
  currentItems: ShoppingItem[];
  onBackToList: () => void;
}

const TEMPLATE_ICONS = ['🛒', '🥞', '🥩', '🥑', '🧼', '🎉', '🧺', '☕', '🍕', '📦'];

export const WeekendTemplateMaster: React.FC<WeekendTemplateMasterProps> = ({
  templates,
  categories,
  currentItems,
  onBackToList,
}) => {
  const { t, getUnitName, getCategoryName, locale } = useLanguage();

  const [selectedTemplateForApply, setSelectedTemplateForApply] = useState<WeekendTemplate | null>(null);
  const [applyMode, setApplyMode] = useState<'merge' | 'replace'>('merge');
  const [selectedItemIndices, setSelectedItemIndices] = useState<Set<number>>(new Set());
  const [isApplying, setIsApplying] = useState(false);

  // Create / Edit Template Modal state
  const [editorMode, setEditorMode] = useState<'create' | 'edit' | null>(null);
  const [editingTemplateId, setEditingTemplateId] = useState<string | null>(null);
  const [formName, setFormName] = useState('');
  const [formDesc, setFormDesc] = useState('');
  const [formIcon, setFormIcon] = useState('🛒');
  const [formTag, setFormTag] = useState('');
  const [formItems, setFormItems] = useState<WeekendTemplateItem[]>([]);
  const [isSavingTemplate, setIsSavingTemplate] = useState(false);

  // Add item inside Template Editor state
  const [newItemTitle, setNewItemTitle] = useState('');
  const [newItemCategoryId, setNewItemCategoryId] = useState(categories[0]?.id || 'cat_produce');
  const [newItemQty, setNewItemQty] = useState(1);
  const [newItemUnit, setNewItemUnit] = useState('pcs');
  const [newItemUrgent, setNewItemUrgent] = useState(false);

  // Delete confirmation & inline feedback
  const [templatePendingDelete, setTemplatePendingDelete] = useState<{
    id: string;
    displayName: string;
  } | null>(null);
  const [inlineNotice, setInlineNotice] = useState<string | null>(null);

  const categoryMap = useMemo(() => {
    const map = new Map<string, Category>();
    categories.forEach((c) => map.set(c.id, c));
    return map;
  }, [categories]);

  const getLocalizedTemplateInfo = (template: WeekendTemplate) => {
    if (template.customized) {
      return {
        name: template.name,
        description: template.description,
        tag: template.tag,
      };
    }

    if (locale === 'uk') {
      if (template.id === 'template_weekend_haul') {
        return {
          name: 'Великий суботній закуп',
          description:
            'Тижневе поповнення: овочі та фрукти, молочні продукти, яйця, м\'ясо та побутові товари.',
          tag: 'Вихідні',
        };
      }
      if (template.id === 'template_weekday_basics') {
        return {
          name: 'Тижневий експрес-набір',
          description: 'Швидкий забіг серед тижня: молоко, батон, масло, банани та кава.',
          tag: 'Експрес',
        };
      }
      if (template.id === 'template_bbq_party') {
        return {
          name: 'Пікнік та барбекю',
          description: 'Бургери, булочки, сир, соуси, напої, вугілля та кавун.',
          tag: 'Пікнік',
        };
      }
      if (template.id === 'template_deep_pantry') {
        return {
          name: 'Запаси та побутова хімія',
          description: 'Засоби для прання, паперові рушники, олія, паста, рис та томати.',
          tag: 'Місяць',
        };
      }
    }
    if (locale === 'ru') {
      if (template.id === 'template_weekend_haul') {
        return {
          name: 'Большая субботняя закупка',
          description:
            'Недельное пополнение: овощи и фрукты, молочные продукты, яйца, мясо и бытовые товары.',
          tag: 'Выходные',
        };
      }
      if (template.id === 'template_weekday_basics') {
        return {
          name: 'Экспресс-набор на неделю',
          description: 'Быстрый закуп среди недели: молоко, батон, масло, бананы и кофе.',
          tag: 'Экспресс',
        };
      }
      if (template.id === 'template_bbq_party') {
        return {
          name: 'Пикник и барбекю',
          description: 'Бургеры, булочки, сыр, соусы, напитки, уголь и арбуз.',
          tag: 'Пикник',
        };
      }
      if (template.id === 'template_deep_pantry') {
        return {
          name: 'Запасы и бытовая химия',
          description: 'Средства для стирки, бумажные полотенца, масло, паста, рис и томаты.',
          tag: 'Месяц',
        };
      }
    }
    return {
      name: template.name,
      description: template.description,
      tag: template.tag,
    };
  };

  const handleOpenApply = (template: WeekendTemplate) => {
    setSelectedTemplateForApply(template);
    const allIndices = new Set<number>();
    template.items.forEach((_, idx) => allIndices.add(idx));
    setSelectedItemIndices(allIndices);
    setApplyMode('merge');
  };

  const handleToggleItemSelection = (index: number) => {
    setSelectedItemIndices((prev) => {
      const next = new Set(prev);
      if (next.has(index)) next.delete(index);
      else next.add(index);
      return next;
    });
  };

  const handleExecuteApply = async () => {
    if (!selectedTemplateForApply) return;
    setIsApplying(true);

    try {
      await firebaseService.applyTemplate(
        selectedTemplateForApply.id,
        applyMode,
        Array.from(selectedItemIndices)
      );

      confetti({
        particleCount: 60,
        spread: 60,
        origin: { y: 0.5 },
      });

      setSelectedTemplateForApply(null);
      onBackToList();
    } catch (e) {
      console.error('Failed to apply template', e);
    } finally {
      setIsApplying(false);
    }
  };

  const resetNewItemInputs = () => {
    setNewItemTitle('');
    setNewItemCategoryId(categories[0]?.id || 'cat_produce');
    setNewItemQty(1);
    setNewItemUnit('pcs');
    setNewItemUrgent(false);
  };

  const handleOpenSnapshotModal = () => {
    const activeItems = currentItems.filter((i) => !i.completed && !i.cancelled);
    if (activeItems.length === 0) {
      setInlineNotice(t.noActiveItemsToSave);
      return;
    }
    setInlineNotice(null);

    const loc = locale === 'uk' ? 'uk-UA' : locale === 'ru' ? 'ru-RU' : 'en-US';
    const datePart = new Date().toLocaleDateString(loc, { month: 'short', day: 'numeric' });
    const defaultName =
      locale === 'uk'
        ? `Мій закуп (${datePart})`
        : locale === 'ru'
          ? `Моя закупка (${datePart})`
          : `My Weekend List (${datePart})`;

    setEditorMode('create');
    setEditingTemplateId(null);
    setFormName(defaultName);
    setFormDesc(
      locale === 'uk'
        ? `Збережено з активного кошика (${activeItems.length} поз.).`
        : locale === 'ru'
          ? `Сохранено из списка (${activeItems.length} поз.).`
          : `Saved from active basket (${activeItems.length} items).`
    );
    setFormIcon('🛒');
    setFormTag(locale === 'uk' ? 'Власний' : locale === 'ru' ? 'Свой' : 'Custom');
    setFormItems(
      activeItems.map((i) => ({
        title: i.title,
        categoryId: i.categoryId,
        quantity: i.quantity || 1,
        unit: i.unit || 'pcs',
        note: i.note,
        estimatedPrice: i.estimatedPrice,
        urgent: Boolean(i.urgent),
      }))
    );
    resetNewItemInputs();
  };

  const handleOpenCreateModal = () => {
    setInlineNotice(null);
    const activeItems = currentItems.filter((i) => !i.completed && !i.cancelled);
    const seedItems: WeekendTemplateItem[] =
      activeItems.length > 0
        ? activeItems.map((i) => ({
            title: i.title,
            categoryId: i.categoryId,
            quantity: i.quantity || 1,
            unit: i.unit || 'pcs',
            note: i.note,
            estimatedPrice: i.estimatedPrice,
            urgent: Boolean(i.urgent),
          }))
        : [
            {
              title: locale === 'uk' ? 'Молоко' : locale === 'ru' ? 'Молоко' : 'Organic Milk',
              categoryId: 'cat_dairy',
              quantity: 1,
              unit: 'pcs',
            },
          ];

    setEditorMode('create');
    setEditingTemplateId(null);
    setFormName('');
    setFormDesc('');
    setFormIcon('🛒');
    setFormTag(locale === 'uk' ? 'Вихідні' : locale === 'ru' ? 'Выходные' : 'Weekend');
    setFormItems(seedItems);
    resetNewItemInputs();
  };

  const handleOpenEditModal = (template: WeekendTemplate) => {
    setInlineNotice(null);
    const locInfo = getLocalizedTemplateInfo(template);
    setEditorMode('edit');
    setEditingTemplateId(template.id);
    setFormName(locInfo.name);
    setFormDesc(locInfo.description);
    setFormIcon(template.icon || '🛒');
    setFormTag(locInfo.tag);
    setFormItems(template.items.map((item) => ({ ...item })));
    resetNewItemInputs();
  };

  const handleAddEditorItem = () => {
    const clean = newItemTitle.trim();
    if (!clean) return;
    setFormItems((prev) => [
      ...prev,
      {
        title: clean,
        categoryId: newItemCategoryId,
        quantity: Math.max(1, Number(newItemQty) || 1),
        unit: newItemUnit,
        urgent: newItemUrgent,
      },
    ]);
    resetNewItemInputs();
  };

  const handleUpdateEditorItem = (index: number, patch: Partial<WeekendTemplateItem>) => {
    setFormItems((prev) =>
      prev.map((item, idx) => (idx === index ? { ...item, ...patch } : item))
    );
  };

  const handleRemoveEditorItem = (index: number) => {
    setFormItems((prev) => prev.filter((_, idx) => idx !== index));
  };

  const handleSaveEditor = async (e: React.FormEvent) => {
    e.preventDefault();
    const cleanName = formName.trim();
    const cleanedItems = formItems
      .map((item) => ({
        ...item,
        title: item.title.trim(),
        quantity: Math.max(1, Number(item.quantity) || 1),
        unit: item.unit || 'pcs',
      }))
      .filter((item) => item.title.length > 0);

    if (!cleanName || cleanedItems.length === 0 || isSavingTemplate) return;

    setIsSavingTemplate(true);
    try {
      const defaultDesc =
        locale === 'uk'
          ? 'Власний шаблон покупок'
          : locale === 'ru'
            ? 'Свой шаблон покупок'
            : 'Custom shopping template';

      if (editorMode === 'edit' && editingTemplateId) {
        await firebaseService.updateTemplate(editingTemplateId, {
          name: cleanName,
          description: formDesc.trim() || defaultDesc,
          icon: formIcon,
          tag: formTag.trim() || 'Custom',
          items: cleanedItems,
        });
      } else {
        await firebaseService.saveTemplate({
          name: cleanName,
          description: formDesc.trim() || defaultDesc,
          icon: formIcon,
          tag: formTag.trim() || 'Custom',
          items: cleanedItems,
          customized: true,
        });
        confetti({ particleCount: 40, spread: 50 });
      }
      setEditorMode(null);
      setEditingTemplateId(null);
    } catch (err) {
      console.error('Failed to save template:', err);
    } finally {
      setIsSavingTemplate(false);
    }
  };

  const handleConfirmDeleteTemplate = async () => {
    if (!templatePendingDelete) return;
    await firebaseService.deleteTemplate(templatePendingDelete.id);
    setTemplatePendingDelete(null);
  };

  return (
    <div className="max-w-4xl mx-auto px-4 sm:px-6 py-8 space-y-6">
      {/* Minimalist Page Header */}
      <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4 pb-4 border-b border-neutral-200">
        <div className="space-y-1">
          <button
            type="button"
            onClick={onBackToList}
            className="inline-flex items-center gap-1.5 text-xs font-medium text-neutral-500 hover:text-neutral-900 mb-1 transition-colors"
          >
            <ArrowLeft className="w-3.5 h-3.5" />
            <span>{t.tabShoppingList}</span>
          </button>
          <h1 className="text-2xl font-bold tracking-tight text-neutral-900">
            {t.weekendMasterTitle}
          </h1>
          <p className="text-xs text-neutral-500 max-w-xl">{t.weekendMasterDesc}</p>
        </div>

        <div className="flex items-center gap-2 shrink-0 flex-wrap">
          <button
            type="button"
            onClick={handleOpenSnapshotModal}
            className="px-3 py-2 rounded-lg border border-neutral-200 bg-white hover:bg-neutral-50 text-neutral-700 font-medium text-xs transition-colors whitespace-nowrap"
          >
            {t.saveCurrentAsTemplate}
          </button>
          <button
            type="button"
            onClick={handleOpenCreateModal}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg bg-neutral-900 hover:bg-neutral-800 text-white font-medium text-xs transition-colors whitespace-nowrap"
          >
            <Plus className="w-3.5 h-3.5" />
            <span>{t.createNewTemplate}</span>
          </button>
        </div>
      </div>

      {inlineNotice && (
        <div className="px-3.5 py-2.5 rounded-lg bg-amber-50 border border-amber-200 text-amber-800 text-xs flex items-center justify-between">
          <span>{inlineNotice}</span>
          <button
            type="button"
            onClick={() => setInlineNotice(null)}
            className="p-0.5 text-amber-700 hover:text-amber-950"
          >
            <X className="w-3.5 h-3.5" />
          </button>
        </div>
      )}

      {/* Templates Grid */}
      {templates.length === 0 ? (
        <div className="bg-white rounded-xl border border-neutral-200 p-10 text-center space-y-3">
          <p className="text-sm font-semibold text-neutral-800">
            {t.availableTemplatesCount(0)}
          </p>
          <button
            type="button"
            onClick={handleOpenCreateModal}
            className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-neutral-900 hover:bg-neutral-800 text-white font-medium text-xs transition-colors"
          >
            <Plus className="w-3.5 h-3.5" />
            <span>{t.createNewTemplate}</span>
          </button>
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          {templates.map((template) => {
            const locInfo = getLocalizedTemplateInfo(template);
            const totalEstCost = template.items.reduce(
              (sum, item) => sum + (item.estimatedPrice || 0) * (item.quantity || 1),
              0
            );

            return (
              <div
                key={template.id}
                className="bg-white rounded-xl border border-neutral-200 p-5 flex flex-col justify-between gap-4 hover:border-neutral-300 transition-colors"
              >
                <div className="space-y-3">
                  <div className="flex items-start justify-between gap-3">
                    <div className="flex items-center gap-2.5 min-w-0">
                      <span className="text-xl shrink-0">{template.icon}</span>
                      <div className="min-w-0">
                        <h3 className="font-semibold text-neutral-900 text-sm truncate">
                          {locInfo.name}
                        </h3>
                        <div className="flex items-center gap-1.5 text-xs text-neutral-400 mt-0.5 tabular-nums">
                          <span>
                            {template.items.length}{' '}
                            {locale === 'uk' ? 'поз.' : locale === 'ru' ? 'поз.' : 'items'}
                          </span>
                          <span aria-hidden="true">·</span>
                          <span>{locInfo.tag}</span>
                          {totalEstCost > 0 && (
                            <>
                              <span aria-hidden="true">·</span>
                              <span>~${totalEstCost.toFixed(2)}</span>
                            </>
                          )}
                        </div>
                      </div>
                    </div>

                    <div className="flex items-center gap-1 shrink-0">
                      <button
                        type="button"
                        onClick={() => handleOpenEditModal(template)}
                        className="text-neutral-400 hover:text-neutral-800 hover:bg-neutral-100 p-1.5 rounded-md transition-colors"
                        title={t.editTemplateBtn}
                      >
                        <Edit3 className="w-3.5 h-3.5" />
                      </button>

                      <button
                        type="button"
                        onClick={() =>
                          setTemplatePendingDelete({
                            id: template.id,
                            displayName: locInfo.name,
                          })
                        }
                        className="text-neutral-400 hover:text-rose-600 hover:bg-rose-50 p-1.5 rounded-md transition-colors"
                        title={t.deleteTemplateBtn}
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                      </button>
                    </div>
                  </div>

                  <p className="text-xs text-neutral-500 leading-relaxed">
                    {locInfo.description}
                  </p>

                  {/* Clean unboxed inline preview */}
                  <p className="text-xs text-neutral-600 leading-relaxed line-clamp-2">
                    {template.items.map((item) => item.title).join(', ')}
                  </p>
                </div>

                <div className="pt-3 border-t border-neutral-100 flex items-center justify-between gap-3">
                  <span className="text-[11px] text-neutral-400 tabular-nums">
                    {template.lastUsedAt
                      ? t.lastUsedOn(new Date(template.lastUsedAt).toLocaleDateString())
                      : ''}
                  </span>

                  <button
                    type="button"
                    onClick={() => handleOpenApply(template)}
                    disabled={template.items.length === 0}
                    className="px-3.5 py-1.5 rounded-lg bg-neutral-900 hover:bg-neutral-800 disabled:opacity-40 text-white font-medium text-xs transition-colors whitespace-nowrap"
                  >
                    {t.applyInOneTap}
                  </button>
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* 1-Tap Apply Modal */}
      {selectedTemplateForApply && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-neutral-950/30 backdrop-blur-xs">
          <div className="bg-white rounded-xl max-w-lg w-full p-6 shadow-xl border border-neutral-200 space-y-5">
            <div className="flex items-start justify-between pb-3 border-b border-neutral-100">
              <div>
                <h3 className="font-semibold text-neutral-900 text-base">
                  {t.applyModalTitle(getLocalizedTemplateInfo(selectedTemplateForApply).name)}
                </h3>
                <p className="text-xs text-neutral-500 mt-0.5">{t.applyModalDesc}</p>
              </div>
              <button
                type="button"
                onClick={() => setSelectedTemplateForApply(null)}
                className="p-1 text-neutral-400 hover:text-neutral-700 rounded-md"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="space-y-2">
              <label className="text-xs font-medium text-neutral-600">{t.applyModeLabel}</label>
              <div className="grid grid-cols-2 gap-2.5">
                <button
                  type="button"
                  onClick={() => setApplyMode('merge')}
                  className={`p-3 rounded-lg border text-left transition-colors ${
                    applyMode === 'merge'
                      ? 'border-neutral-900 bg-neutral-50'
                      : 'border-neutral-200 hover:bg-neutral-50'
                  }`}
                >
                  <div className="flex items-center justify-between">
                    <span className="font-medium text-xs text-neutral-900">
                      {t.modeMergeTitle}
                    </span>
                    {applyMode === 'merge' && <CheckCircle2 className="w-3.5 h-3.5 text-neutral-900" />}
                  </div>
                  <p className="text-[11px] text-neutral-500 mt-1 leading-snug">
                    {t.modeMergeDesc}
                  </p>
                </button>

                <button
                  type="button"
                  onClick={() => setApplyMode('replace')}
                  className={`p-3 rounded-lg border text-left transition-colors ${
                    applyMode === 'replace'
                      ? 'border-neutral-900 bg-neutral-50'
                      : 'border-neutral-200 hover:bg-neutral-50'
                  }`}
                >
                  <div className="flex items-center justify-between">
                    <span className="font-medium text-xs text-neutral-900">
                      {t.modeReplaceTitle}
                    </span>
                    {applyMode === 'replace' && (
                      <CheckCircle2 className="w-3.5 h-3.5 text-neutral-900" />
                    )}
                  </div>
                  <p className="text-[11px] text-neutral-500 mt-1 leading-snug">
                    {t.modeReplaceDesc}
                  </p>
                </button>
              </div>
            </div>

            <div className="space-y-2">
              <div className="flex items-center justify-between">
                <span className="text-xs font-medium text-neutral-600 tabular-nums">
                  {t.selectItemsToInclude(
                    selectedItemIndices.size,
                    selectedTemplateForApply.items.length
                  )}
                </span>
                <button
                  type="button"
                  onClick={() => {
                    if (selectedItemIndices.size === selectedTemplateForApply.items.length) {
                      setSelectedItemIndices(new Set());
                    } else {
                      const all = new Set<number>();
                      selectedTemplateForApply.items.forEach((_, i) => all.add(i));
                      setSelectedItemIndices(all);
                    }
                  }}
                  className="text-xs text-neutral-700 font-medium hover:underline"
                >
                  {selectedItemIndices.size === selectedTemplateForApply.items.length
                    ? t.deselectAllBtn
                    : t.selectAllBtn}
                </button>
              </div>

              <div className="max-h-52 overflow-y-auto divide-y divide-neutral-100 border border-neutral-200 rounded-lg">
                {selectedTemplateForApply.items.map((item, idx) => {
                  const isChecked = selectedItemIndices.has(idx);
                  const cat = categoryMap.get(item.categoryId);

                  return (
                    <div
                      key={idx}
                      onClick={() => handleToggleItemSelection(idx)}
                      className={`flex items-center justify-between px-3 py-2 cursor-pointer text-xs transition-colors ${
                        isChecked ? 'bg-white hover:bg-neutral-50' : 'bg-neutral-50 opacity-50'
                      }`}
                    >
                      <div className="flex items-center gap-2.5">
                        <input
                          type="checkbox"
                          checked={isChecked}
                          onChange={() => {}}
                          className="w-3.5 h-3.5 rounded text-neutral-900 focus:ring-neutral-900"
                        />
                        <span>{cat?.icon || '🛒'}</span>
                        <span className="font-medium text-neutral-800">{item.title}</span>
                        <span className="text-neutral-400 tabular-nums">
                          {item.quantity} {getUnitName(item.unit)}
                        </span>
                      </div>
                      {item.estimatedPrice && (
                        <span className="text-neutral-400 tabular-nums">
                          ~${(item.estimatedPrice * item.quantity).toFixed(2)}
                        </span>
                      )}
                    </div>
                  );
                })}
              </div>
            </div>

            <div className="flex items-center justify-end gap-2 pt-3 border-t border-neutral-100">
              <button
                type="button"
                onClick={() => setSelectedTemplateForApply(null)}
                className="px-4 py-2 rounded-lg text-neutral-600 hover:bg-neutral-100 text-xs font-medium"
              >
                {t.cancelBtn}
              </button>
              <button
                type="button"
                disabled={selectedItemIndices.size === 0 || isApplying}
                onClick={handleExecuteApply}
                className="px-4 py-2 rounded-lg bg-emerald-600 hover:bg-emerald-700 disabled:opacity-50 text-white text-xs font-medium transition-colors"
              >
                {isApplying ? t.loadingItemsBtn : t.loadItemsIntoListBtn(selectedItemIndices.size)}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Create / Edit Template Modal */}
      {editorMode && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-4 bg-neutral-950/35 backdrop-blur-xs">
          <div className="bg-white rounded-xl max-w-2xl w-full max-h-[90vh] flex flex-col shadow-xl border border-neutral-200 overflow-hidden">
            <div className="flex items-center justify-between px-6 py-4 border-b border-neutral-100 shrink-0">
              <h3 className="font-semibold text-neutral-900 text-base">
                {editorMode === 'edit' ? t.editTemplateTitle : t.createNewTemplate}
              </h3>
              <button
                type="button"
                onClick={() => setEditorMode(null)}
                className="p-1 text-neutral-400 hover:text-neutral-700 rounded-md"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <form onSubmit={handleSaveEditor} className="flex flex-col flex-1 min-h-0">
              <div className="flex-1 overflow-y-auto p-6 space-y-4">
                <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                  <div className="sm:col-span-2">
                    <label className="block text-xs font-medium text-neutral-600 mb-1">
                      {t.templateNameLabel}
                    </label>
                    <input
                      type="text"
                      value={formName}
                      onChange={(e) => setFormName(e.target.value)}
                      className="w-full px-3 py-2 rounded-lg bg-neutral-50 border border-neutral-200 text-sm focus:outline-none focus:border-neutral-400 focus:bg-white"
                      required
                    />
                  </div>

                  <div className="grid grid-cols-2 gap-2">
                    <div>
                      <label className="block text-xs font-medium text-neutral-600 mb-1">
                        {t.templateIconLabel}
                      </label>
                      <select
                        value={formIcon}
                        onChange={(e) => setFormIcon(e.target.value)}
                        className="w-full px-2.5 py-2 rounded-lg bg-neutral-50 border border-neutral-200 text-sm"
                      >
                        {TEMPLATE_ICONS.map((icon) => (
                          <option key={icon} value={icon}>
                            {icon}
                          </option>
                        ))}
                      </select>
                    </div>

                    <div>
                      <label className="block text-xs font-medium text-neutral-600 mb-1">
                        {t.templateTagLabel}
                      </label>
                      <input
                        type="text"
                        value={formTag}
                        onChange={(e) => setFormTag(e.target.value)}
                        className="w-full px-2.5 py-2 rounded-lg bg-neutral-50 border border-neutral-200 text-sm focus:outline-none focus:border-neutral-400 focus:bg-white"
                      />
                    </div>
                  </div>
                </div>

                <div>
                  <label className="block text-xs font-medium text-neutral-600 mb-1">
                    {t.templateDescLabel}
                  </label>
                  <input
                    type="text"
                    value={formDesc}
                    onChange={(e) => setFormDesc(e.target.value)}
                    className="w-full px-3 py-2 rounded-lg bg-neutral-50 border border-neutral-200 text-sm focus:outline-none focus:border-neutral-400 focus:bg-white"
                  />
                </div>

                {/* Add item inside template */}
                <div className="pt-2 border-t border-neutral-100 space-y-2.5">
                  <div className="flex items-center justify-between">
                    <span className="text-xs font-semibold text-neutral-800 tabular-nums">
                      {t.templateItemsLabel(formItems.length)}
                    </span>
                  </div>

                  <div className="flex flex-col sm:flex-row items-stretch sm:items-center gap-1.5 bg-neutral-50 p-2 rounded-lg border border-neutral-200">
                    <input
                      type="text"
                      placeholder={t.quickAddPlaceholder}
                      value={newItemTitle}
                      onChange={(e) => setNewItemTitle(e.target.value)}
                      onKeyDown={(e) => {
                        if (e.key === 'Enter') {
                          e.preventDefault();
                          handleAddEditorItem();
                        }
                      }}
                      className="flex-1 px-2.5 py-1.5 rounded-md bg-white border border-neutral-200 text-xs focus:outline-none focus:border-neutral-400"
                    />
                    <div className="flex items-center gap-1.5 flex-wrap sm:flex-nowrap">
                      <select
                        value={newItemCategoryId}
                        onChange={(e) => setNewItemCategoryId(e.target.value)}
                        className="px-2 py-1.5 rounded-md bg-white border border-neutral-200 text-xs"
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
                        value={newItemQty}
                        onChange={(e) => setNewItemQty(Math.max(1, parseInt(e.target.value) || 1))}
                        className="w-12 px-1.5 py-1.5 rounded-md bg-white border border-neutral-200 text-xs text-center tabular-nums"
                      />

                      <select
                        value={newItemUnit}
                        onChange={(e) => setNewItemUnit(e.target.value)}
                        className="px-2 py-1.5 rounded-md bg-white border border-neutral-200 text-xs"
                      >
                        {Object.keys(t.units).map((u) => (
                          <option key={u} value={u}>
                            {t.units[u]}
                          </option>
                        ))}
                      </select>

                      <button
                        type="button"
                        onClick={() => setNewItemUrgent(!newItemUrgent)}
                        className={`p-1.5 rounded-md border transition-colors ${
                          newItemUrgent
                            ? 'bg-rose-50 border-rose-200 text-rose-600'
                            : 'bg-white border-neutral-200 text-neutral-400'
                        }`}
                        title={t.urgentLabel}
                      >
                        <Flame className="w-3.5 h-3.5" />
                      </button>

                      <button
                        type="button"
                        onClick={handleAddEditorItem}
                        disabled={!newItemTitle.trim()}
                        className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-md bg-neutral-900 hover:bg-neutral-800 disabled:opacity-40 text-white text-xs font-medium whitespace-nowrap"
                      >
                        <Plus className="w-3.5 h-3.5" />
                        <span>{t.addItemToTemplateBtn}</span>
                      </button>
                    </div>
                  </div>

                  {/* Editable items list */}
                  {formItems.length === 0 ? (
                    <p className="text-xs text-amber-700 bg-amber-50 border border-amber-200 rounded-lg px-3 py-2">
                      {t.emptyTemplateItemsHint}
                    </p>
                  ) : (
                    <div className="border border-neutral-200 rounded-lg divide-y divide-neutral-100">
                      {formItems.map((item, idx) => (
                        <div
                          key={idx}
                          className="flex flex-col sm:flex-row sm:items-center gap-1.5 px-2.5 py-2 bg-white"
                        >
                          <input
                            type="text"
                            value={item.title}
                            onChange={(e) =>
                              handleUpdateEditorItem(idx, { title: e.target.value })
                            }
                            className="flex-1 px-2 py-1 rounded-md bg-neutral-50 border border-neutral-200 text-xs focus:outline-none focus:border-neutral-400 focus:bg-white"
                          />

                          <div className="flex items-center gap-1.5">
                            <select
                              value={item.categoryId}
                              onChange={(e) =>
                                handleUpdateEditorItem(idx, { categoryId: e.target.value })
                              }
                              className="px-2 py-1 rounded-md bg-neutral-50 border border-neutral-200 text-xs"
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
                              value={item.quantity}
                              onChange={(e) =>
                                handleUpdateEditorItem(idx, {
                                  quantity: Math.max(1, parseInt(e.target.value) || 1),
                                })
                              }
                              className="w-12 px-1.5 py-1 rounded-md bg-neutral-50 border border-neutral-200 text-xs text-center tabular-nums"
                            />

                            <select
                              value={item.unit}
                              onChange={(e) =>
                                handleUpdateEditorItem(idx, { unit: e.target.value })
                              }
                              className="px-2 py-1 rounded-md bg-neutral-50 border border-neutral-200 text-xs"
                            >
                              {Object.keys(t.units).map((u) => (
                                <option key={u} value={u}>
                                  {t.units[u]}
                                </option>
                              ))}
                            </select>

                            <button
                              type="button"
                              onClick={() =>
                                handleUpdateEditorItem(idx, { urgent: !item.urgent })
                              }
                              className={`p-1 rounded-md border transition-colors ${
                                item.urgent
                                  ? 'bg-rose-50 border-rose-200 text-rose-600'
                                  : 'bg-neutral-50 border-neutral-200 text-neutral-400'
                              }`}
                              title={t.urgentLabel}
                            >
                              <Flame className="w-3.5 h-3.5" />
                            </button>

                            <button
                              type="button"
                              onClick={() => handleRemoveEditorItem(idx)}
                              className="p-1 rounded-md text-neutral-400 hover:text-rose-600 hover:bg-rose-50 transition-colors"
                              title={t.deleteItemBtn}
                            >
                              <Trash2 className="w-3.5 h-3.5" />
                            </button>
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              </div>

              <div className="flex items-center justify-end gap-2 px-6 py-3.5 border-t border-neutral-100 bg-neutral-50/70 shrink-0">
                <button
                  type="button"
                  onClick={() => setEditorMode(null)}
                  className="px-4 py-2 rounded-lg text-neutral-600 hover:bg-neutral-200/60 text-xs font-medium"
                >
                  {t.cancelBtn}
                </button>
                <button
                  type="submit"
                  disabled={!formName.trim() || formItems.length === 0 || isSavingTemplate}
                  className="px-4 py-2 rounded-lg bg-emerald-600 hover:bg-emerald-700 disabled:opacity-45 text-white text-xs font-medium transition-colors"
                >
                  {t.saveTemplateChangesBtn}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Delete Template Confirmation Modal */}
      {templatePendingDelete && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-neutral-950/35 backdrop-blur-xs">
          <div className="bg-white rounded-xl max-w-sm w-full p-5 shadow-xl border border-neutral-200 space-y-4">
            <h3 className="text-sm font-semibold text-neutral-900">
              {t.confirmDeleteTemplate(templatePendingDelete.displayName)}
            </h3>
            <div className="flex items-center justify-end gap-2">
              <button
                type="button"
                onClick={() => setTemplatePendingDelete(null)}
                className="px-3.5 py-1.5 rounded-lg text-neutral-600 hover:bg-neutral-100 text-xs font-medium"
              >
                {t.cancelBtn}
              </button>
              <button
                type="button"
                onClick={handleConfirmDeleteTemplate}
                className="px-3.5 py-1.5 rounded-lg bg-rose-600 hover:bg-rose-700 text-white text-xs font-medium"
              >
                {t.confirmDeleteActionBtn}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
