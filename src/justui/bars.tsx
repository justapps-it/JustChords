// Copiato da justapps-it/justUi (commit e35f7ab). Licenza AGPL-3.0.
// Le barre per telefono di just UI: schermata, app bar che si chiude in una cornice e tab bar
// che si trasforma (schede, ricerca, selezione). Si posizionano dentro MobileScreen.
import { ChevronLeft, Search, X, type LucideIcon } from "lucide-react";
import { useEffect, useRef, useState, type ComponentProps, type CSSProperties, type ReactNode } from "react";
import { cx } from "./cx";

/** Un'azione con icona: app bar, selezione, menu di riga e tasto che si apre */
export interface MobileAction {
  icon: LucideIcon;
  label: string;
  onClick: () => void;
  /** Azione che cancella: testo rosso */
  danger?: boolean;
}

/* ───────────── Schermata ───────────── */

export interface MobileScreenProps {
  /** L'app bar. Con una funzione riceve true quando il contenuto è stato fatto scorrere */
  header?: ReactNode | ((scrolled: boolean) => ReactNode);
  /** La tab bar o la barra messaggi */
  footer?: ReactNode;
  /** Quello che sta sopra al contenuto: tasto che si apre, avviso */
  floating?: ReactNode;
  children: ReactNode;
  className?: string;
  style?: CSSProperties;
}

/** La schermata che tiene insieme barre, contenuto che scorre e sfumature in alto e in basso. */
export function MobileScreen({ header, footer, floating, children, className, style }: MobileScreenProps) {
  const [scrolled, setScrolled] = useState(false);
  return (
    <div className={cx("ju-screen", className)} style={style}>
      <div className={cx("ju-screen__scroll", !!header && "has-header", !!footer && "has-footer")} onScroll={(e) => setScrolled(e.currentTarget.scrollTop > 24)}>
        {children}
      </div>
      {header && <div className="ju-screen__top" />}
      {footer && <div className="ju-screen__bottom" />}
      {typeof header === "function" ? header(scrolled) : header}
      {floating}
      {footer}
    </div>
  );
}

/* ───────────── App bar ───────────── */

export interface AppBarProps {
  title: ReactNode;
  /** Si vede solo quando la barra è in cornice */
  subtitle?: ReactNode;
  /** L'iniziale o l'immagine del profilo, a sinistra nella cornice */
  avatar?: ReactNode;
  onProfile?: () => void;
  /** Freccia indietro al posto del profilo: la barra resta sempre in cornice */
  onBack?: () => void;
  actions?: MobileAction[];
  /** false: titolo libero. true: cornice piena. Di solito segue lo scorrimento */
  framed?: boolean;
  className?: string;
  style?: CSSProperties;
}

/** Titolo grande e libero che, scorrendo, si chiude in una cornice come quella della tab bar. */
export function AppBar({ title, subtitle, avatar, onProfile, onBack, actions = [], framed, className, style }: AppBarProps) {
  const closed = framed || !!onBack;
  const width = actions.length ? Math.max(70, actions.length * 55 + 13) : 0;
  return (
    <header className={cx("ju-appbar", closed && "is-framed", !onBack && avatar == null && "is-bare", className)} style={{ "--ju-appbar-actions": `${width}px`, ...style } as CSSProperties}>
      <div className="ju-appbar__frame" style={{ opacity: closed || width ? 1 : 0 }} />
      <button type="button" className="ju-appbar__avatar" aria-label={onBack ? "Indietro" : "Profilo"} onClick={onBack ?? onProfile} inert={!closed}>
        {onBack ? <ChevronLeft size={24} /> : avatar}
      </button>
      <h1 className="ju-appbar__title" title={typeof title === "string" ? title : undefined}>{title}</h1>
      <span className="ju-appbar__subtitle">{subtitle}</span>
      <div className="ju-appbar__actions">
        {actions.map((a) => (
          <button type="button" key={a.label} className="ju-piece" aria-label={a.label} title={a.label} onClick={a.onClick}>
            <a.icon size={20} />
          </button>
        ))}
      </div>
    </header>
  );
}

/* ───────────── Tab bar ───────────── */

export interface TabBarItem {
  id: string;
  label: string;
  icon: LucideIcon;
  /** Icona al posto di quella normale quando la scheda è aperta, per esempio piena invece che a contorno */
  activeIcon?: LucideIcon;
  /** Numero o testo breve sull'icona. I numeri oltre badgeMax diventano "99+" */
  badge?: number | string;
  /** Un pallino sull'icona: c'è qualcosa di nuovo, senza dire quanto */
  dot?: boolean;
  /** Scheda visibile ma non toccabile */
  disabled?: boolean;
}

/** Quello che sta succedendo adesso: un timer, una registrazione, un caricamento */
export interface TabBarActivity {
  label: ReactNode;
  /** Riga piccola sotto, per esempio il tempo o la percentuale */
  detail?: ReactNode;
  icon?: LucideIcon;
  /** Da 0 a 1: riempie la barra da sinistra */
  progress?: number;
  /** I tasti a destra, per esempio pausa e stop */
  controls?: MobileAction[];
  /** Tocco sul testo: di solito apre la schermata dell'attività */
  onOpen?: () => void;
}

/** Le modifiche in corso: le schede diventano Annulla e Salva */
export interface TabBarEditing {
  onCancel: () => void;
  onSave: () => void;
  cancelLabel?: string;
  saveLabel?: string;
  saveDisabled?: boolean;
}

/** Una procedura a più passi: Indietro, i pallini e Avanti */
export interface TabBarSteps {
  count: number;
  /** Il passo attuale, da 0 */
  current: number;
  onBack: () => void;
  onNext: () => void;
  /** Avanti sull'ultimo passo. Senza, chiama onNext */
  onDone?: () => void;
  nextLabel?: string;
  doneLabel?: string;
  backLabel?: string;
  /** false: Avanti spento finché il passo non è completo */
  canNext?: boolean;
}

export interface TabBarProps extends Omit<ComponentProps<"div">, "onChange" | "children"> {
  tabs: TabBarItem[];
  value: string;
  onChange: (id: string) => void;
  /** Tocco sulla scheda già aperta: di solito torna in cima o alla radice della sezione */
  onReselect?: (id: string) => void;
  /** Il cerchio fa questa azione, per esempio crea, al posto della ricerca */
  primaryAction?: MobileAction;
  /** Attività in corso: le schede lasciano il posto a testo, avanzamento e tasti, senza cerchio */
  activity?: TabBarActivity;
  /** Modifiche in corso: le schede diventano Annulla e Salva e il cerchio sparisce */
  editing?: TabBarEditing;
  /** Procedura a passi: Indietro, i pallini e Avanti, senza cerchio */
  steps?: TabBarSteps;
  /** Default 22 */
  iconSize?: number;
  /** Default 99: oltre diventa "99+" */
  badgeMax?: number;
  /** false: barra piena invece che di vetro sfocato */
  glass?: boolean;
  /** "absolute" (default) dentro MobileScreen, "fixed" sulla pagina, "static" nel flusso */
  position?: "absolute" | "fixed" | "static";
  /** Il nome della barra per i lettori di schermo. Default "Schede" */
  navLabel?: string;
  /** Ricerca aperta: le schede si stringono e il cerchio diventa un campo */
  searching?: boolean;
  onSearchingChange?: (open: boolean) => void;
  query?: string;
  onQueryChange?: (query: string) => void;
  /** Invio nel campo di ricerca */
  onSearchSubmit?: (query: string) => void;
  searchPlaceholder?: string;
  /** Il nome del cerchio. Default "Cerca" */
  searchLabel?: string;
  /** Icona del cerchio al posto della lente */
  searchIcon?: LucideIcon;
  /** Quanti elementi sono scelti: sopra lo zero le schede lasciano il posto alle azioni */
  selected?: number;
  selectionActions?: MobileAction[];
  onCancelSelection?: () => void;
  /** Il testo del contatore. Default "1 scelta" / "N scelte" */
  selectionLabel?: (count: number) => string;
  /** Il nome della X che annulla la selezione. Default "Annulla selezione" */
  cancelSelectionLabel?: string;
}

const defaultSelectionLabel = (n: number) => (n === 1 ? "1 scelta" : `${n} scelte`);

/** Tiene l'ultimo valore definito, così il contenuto resta mentre la barra torna alle schede */
function useLast<T>(value: T | undefined) {
  const last = useRef(value);
  if (value !== undefined) last.current = value;
  return last.current;
}

/**
 * Schede in una cornice e un cerchio staccato per ricerca o azione. La stessa barra diventa
 * campo di ricerca, barra di selezione, attività in corso, Annulla e Salva o procedura a passi.
 */
export function TabBar({
  tabs,
  value,
  onChange,
  onReselect,
  primaryAction,
  activity,
  editing,
  steps,
  iconSize = 22,
  badgeMax = 99,
  glass = true,
  position = "absolute",
  navLabel = "Schede",
  searching = false,
  onSearchingChange,
  query = "",
  onQueryChange,
  onSearchSubmit,
  searchPlaceholder = "Cerca",
  searchLabel = "Cerca",
  searchIcon: SearchIcon = Search,
  selected = 0,
  selectionActions = [],
  onCancelSelection,
  selectionLabel = defaultSelectionLabel,
  cancelSelectionLabel = "Annulla selezione",
  className,
  ...rest
}: TabBarProps) {
  const input = useRef<HTMLInputElement>(null);
  const selecting = selected > 0;
  // Una cosa alla volta: la selezione vince, poi le modifiche, i passi e l'attività
  const mode = selecting ? "selecting" : editing ? "editing" : steps ? "steps" : activity ? "activity" : "tabs";
  const isSearching = searching && mode === "tabs";
  const canSearch = !!onSearchingChange && !primaryAction;
  const hasCircle = canSearch || !!primaryAction || selecting;
  const lastCount = useLast(selecting ? selected : undefined) ?? 1;
  const lastActivity = useLast(activity);
  const lastEditing = useLast(editing);
  const lastSteps = useLast(steps);

  const wasSearching = useRef(isSearching);
  useEffect(() => {
    if (wasSearching.current === isSearching) return;
    wasSearching.current = isSearching;
    if (isSearching) input.current?.focus({ preventScroll: true });
    else input.current?.blur();
  }, [isSearching]);

  useEffect(() => {
    if (!isSearching && !selecting) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key !== "Escape") return;
      if (selecting) onCancelSelection?.();
      else onSearchingChange?.(false);
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [isSearching, selecting, onCancelSelection, onSearchingChange]);

  const onCircle = () => {
    if (selecting) onCancelSelection?.();
    else if (primaryAction) primaryAction.onClick();
    else if (isSearching) input.current?.focus();
    else onSearchingChange?.(true);
  };

  const badgeText = (badge: number | string) => (typeof badge === "number" && badge > badgeMax ? `${badgeMax}+` : String(badge));
  const CircleIcon = primaryAction ? primaryAction.icon : SearchIcon;
  const lastStep = lastSteps ? lastSteps.current >= lastSteps.count - 1 : false;
  const progress = lastActivity?.progress;

  return (
    <div
      className={cx(
        "ju-tabbar",
        `is-${mode}`,
        isSearching && "is-searching",
        primaryAction && "has-action",
        !glass && "is-solid",
        position !== "absolute" && `is-${position}`,
        className,
      )}
      {...rest}
    >
      <div className="ju-tabbar__box">
        <nav className="ju-tabbar__tabs" aria-label={navLabel} inert={mode !== "tabs"}>
          {tabs.map((tab) => {
            const active = tab.id === value;
            const Icon = active && tab.activeIcon ? tab.activeIcon : tab.icon;
            const hasBadge = tab.badge !== undefined && tab.badge !== 0 && tab.badge !== "";
            return (
              <button
                type="button"
                key={tab.id}
                className={cx("ju-piece", active && "is-active")}
                aria-label={isSearching && active ? `Torna a ${tab.label}` : hasBadge ? `${tab.label}, ${badgeText(tab.badge!)}` : tab.label}
                aria-current={active ? "page" : undefined}
                disabled={tab.disabled}
                tabIndex={isSearching && !active ? -1 : 0}
                onClick={() => {
                  if (isSearching) return onSearchingChange?.(false);
                  if (active) return onReselect?.(tab.id);
                  onChange(tab.id);
                }}
              >
                <Icon size={iconSize} />
                {hasBadge ? <em className="ju-tabbar__badge" aria-hidden>{badgeText(tab.badge!)}</em> : tab.dot ? <i className="ju-tabbar__dot" aria-hidden /> : null}
              </button>
            );
          })}
        </nav>

        <div className="ju-tabbar__layer ju-tabbar__selection" inert={mode !== "selecting"}>
          <div className="ju-piece ju-tabbar__count" aria-live="polite">
            {selectionLabel(lastCount)}
          </div>
          {selectionActions.map((a) => (
            <button type="button" key={a.label} className={cx("ju-piece", a.danger && "is-danger")} aria-label={a.label} title={a.label} onClick={a.onClick}>
              <a.icon size={iconSize} />
            </button>
          ))}
        </div>

        {lastActivity && (
          <div className="ju-tabbar__layer ju-tabbar__activity" inert={mode !== "activity"}>
            {(() => {
              const Info = lastActivity.onOpen ? "button" : "div";
              return (
                <Info type={lastActivity.onOpen ? "button" : undefined} className="ju-piece ju-tabbar__info" onClick={lastActivity.onOpen}>
                  {progress !== undefined && (
                    <i
                      className="ju-tabbar__fill"
                      role="progressbar"
                      aria-valuemin={0}
                      aria-valuemax={100}
                      aria-valuenow={Math.round(Math.min(1, Math.max(0, progress)) * 100)}
                      style={{ "--ju-progress": Math.min(1, Math.max(0, progress)) } as CSSProperties}
                    />
                  )}
                  {lastActivity.icon && <lastActivity.icon size={iconSize} />}
                  <span aria-live="polite">
                    <b>{lastActivity.label}</b>
                    {lastActivity.detail != null && <small>{lastActivity.detail}</small>}
                  </span>
                </Info>
              );
            })()}
            {(lastActivity.controls ?? []).map((a) => (
              <button type="button" key={a.label} className={cx("ju-piece", a.danger && "is-danger")} aria-label={a.label} title={a.label} onClick={a.onClick}>
                <a.icon size={iconSize} />
              </button>
            ))}
          </div>
        )}

        {lastEditing && (
          <div className="ju-tabbar__layer ju-tabbar__editing" inert={mode !== "editing"}>
            <button type="button" className="ju-piece" onClick={lastEditing.onCancel}>
              {lastEditing.cancelLabel ?? "Annulla"}
            </button>
            <button type="button" className="ju-piece ju-tabbar__save" disabled={lastEditing.saveDisabled} onClick={lastEditing.onSave}>
              {lastEditing.saveLabel ?? "Salva"}
            </button>
          </div>
        )}

        {lastSteps && (
          <div className="ju-tabbar__layer ju-tabbar__steps" inert={mode !== "steps"}>
            <button type="button" className="ju-piece" aria-label={lastSteps.backLabel ?? "Indietro"} title={lastSteps.backLabel ?? "Indietro"} disabled={lastSteps.current <= 0} onClick={lastSteps.onBack}>
              <ChevronLeft size={iconSize} />
            </button>
            <div className="ju-piece ju-tabbar__dots" role="status" aria-label={`Passo ${lastSteps.current + 1} di ${lastSteps.count}`}>
              {Array.from({ length: lastSteps.count }, (_, i) => (
                <i key={i} className={cx(i === lastSteps.current && "is-on", i < lastSteps.current && "is-done")} />
              ))}
            </div>
            <button
              type="button"
              className="ju-piece ju-tabbar__next"
              disabled={lastSteps.canNext === false}
              onClick={lastStep ? (lastSteps.onDone ?? lastSteps.onNext) : lastSteps.onNext}
            >
              {lastStep ? (lastSteps.doneLabel ?? "Fine") : (lastSteps.nextLabel ?? "Avanti")}
            </button>
          </div>
        )}
      </div>

      {hasCircle && (
        <div className="ju-tabbar__search" inert={mode === "activity" || mode === "editing" || mode === "steps"}>
          <button
            type="button"
            className="ju-tabbar__circle"
            aria-label={selecting ? cancelSelectionLabel : primaryAction ? primaryAction.label : searchLabel}
            title={!selecting && primaryAction ? primaryAction.label : undefined}
            onClick={onCircle}
          >
            <span className="ju-tabbar__icon-search"><CircleIcon size={iconSize} /></span>
            <span className="ju-tabbar__icon-close"><X size={iconSize} /></span>
          </button>
          {canSearch && (
            <input
              ref={input}
              type="search"
              enterKeyHint="search"
              value={query}
              onChange={(e) => onQueryChange?.(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === "Enter") onSearchSubmit?.(query);
              }}
              placeholder={searchPlaceholder}
              aria-label={searchPlaceholder}
              tabIndex={isSearching ? 0 : -1}
            />
          )}
          {isSearching && canSearch && (
            <button
              type="button"
              className="ju-tabbar__clear"
              aria-label={query ? "Cancella testo" : "Chiudi ricerca"}
              onClick={() => {
                if (!query) return onSearchingChange?.(false);
                onQueryChange?.("");
                input.current?.focus();
              }}
            >
              <X size={18} />
            </button>
          )}
        </div>
      )}
    </div>
  );
}
