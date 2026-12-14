import type { LucideIcon } from 'lucide-react';
import { useUI } from '../contexts/UIContext';

export interface NavItem<S extends string = string> {
  id: S;
  labelKey: string;
  icon: LucideIcon;
}

interface BottomNavProps<S extends string> {
  items: NavItem<S>[];
  activeId: S;
  onSelect: (id: S) => void;
  label?: string;
}

/**
 * Primary navigation for narrow screens. The desktop navigation lives in the
 * header (`hidden md:flex`); this bar takes over below the `md` breakpoint.
 * Labels come from the same i18n keys so both navs stay in sync.
 */
export default function BottomNav<S extends string>({
  items,
  activeId,
  onSelect,
  label,
}: BottomNavProps<S>) {
  const { t } = useUI();

  return (
    <nav
      aria-label={label ?? t('common.navigation')}
      className="safe-bottom safe-x fixed inset-x-0 bottom-0 z-50 border-t border-gray-700 bg-gray-800/95 backdrop-blur-lg md:hidden"
    >
      <ul className="mx-auto flex max-w-md items-stretch justify-around px-1 pt-1">
        {items.map(item => {
          const Icon = item.icon;
          const isActive = activeId === item.id;
          return (
            <li key={item.id} className="min-w-0 flex-1">
              <button
                type="button"
                onClick={() => onSelect(item.id)}
                aria-label={t(item.labelKey)}
                aria-current={isActive ? 'page' : undefined}
                className={`focus-ring flex w-full flex-col items-center gap-0.5 rounded-xl px-0.5 py-2 text-[9px] font-semibold leading-tight transition-colors duration-200 ${
                  isActive ? 'text-blue-400' : 'text-gray-400 hover:text-gray-200'
                }`}
              >
                <Icon
                  className={`h-5 w-5 flex-shrink-0 ${isActive ? 'drop-shadow-sm' : ''}`}
                  aria-hidden="true"
                />
                <span className="max-w-full truncate">{t(item.labelKey)}</span>
                {isActive && (
                  <span aria-hidden="true" className="mt-0.5 h-0.5 w-4 rounded-full bg-blue-400" />
                )}
              </button>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}
