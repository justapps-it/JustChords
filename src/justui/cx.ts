// Copiato da justapps-it/justUi (commit e35f7ab). Licenza AGPL-3.0.
/** Unisce le classi CSS, ignorando i valori vuoti */
export function cx(...classes: Array<string | false | null | undefined>) {
  return classes.filter(Boolean).join(" ")
}
