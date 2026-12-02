/**
 * Le gabarit (Root) place ce rail dans un conteneur `.vsco-body` (flex en ligne) à côté de la zone défilante.
 *
 * Barre de navigation entre les modules de vie scolaire (Présences, Incidents, Publipostage, Statistiques) :
 * rail d'icônes à gauche, comme le menu de l'ancienne interface AngularJS (sniplet `navigation` de Présences).
 *
 * FICHIER IDENTIQUE dans chaque front React de la suite (`<module>/frontend/src/components/ViescoNav.tsx`) :
 * les quatre fronts sont des paquets distincts, sans bibliothèque commune. Toute modification se reporte dans les quatre.
 *
 * Chaque entrée n'apparaît qu'avec le droit qui l'ouvre (mêmes droits que l'ancien menu). Les liens sont des
 * adresses complètes (`/incidents#/`) : changer de module recharge la page, rester dans le module ne change que
 * le fragment et le routeur à hachage suit. Ex. depuis `/incidents#/`, « Appels » mène à `/presences#/registre`.
 */
import { useEffect, useState } from 'react';

import { useEdificeClient, useHasWorkflow } from '@open-ent/react';

const W = {
  presences: 'fr.openent.presences.controller.PresencesController|view',
  readRegister: 'fr.openent.presences.controller.RegisterController|getRegister',
  readEvent: 'fr.openent.presences.controller.events.EventController|getEvents',
  readEventRestricted: 'fr.openent.presences.controller.FakeRight|readEventRestricted',
  widgetAlerts: 'fr.openent.presences.controller.FakeRight|widgetAlerts',
  manageStatements: 'fr.openent.presences.controller.StatementAbsenceController|validate',
  manageStatementsRestricted: 'fr.openent.presences.controller.FakeRight|manageAbsenceStatementsRestricted',
  readExemption: 'fr.openent.presences.controller.ExemptionController|getExemptions',
  readExemptionRestricted: 'fr.openent.presences.controller.FakeRight|readExemptionRestricted',
  manageCollectiveAbsences: 'fr.openent.presences.controller.CollectiveAbsenceController|manageCollectiveAbsences',
  readPresences: 'fr.openent.presences.controller.FakeRight|readPresence',
  readPresenceRestricted: 'fr.openent.presences.controller.FakeRight|readPresenceRestricted',
  incidents: 'fr.openent.incidents.controller.IncidentsController|view',
  readPunishment: 'fr.openent.incidents.controller.FakeRight|punishmentsView',
  readSanction: 'fr.openent.incidents.controller.FakeRight|sanctionsView',
  massmailing: 'fr.openent.massmailing.controller.MassmailingController|view',
  statistics: 'fr.openent.statistics_presences.controller.StatisticsController|view',
} as const;

/** Tableau stable (hors rendu) : le hook relance sa requête à chaque nouvelle référence. */
const WORKFLOWS = Object.values(W);

type Key = keyof typeof W;

interface Entry {
  id: string;
  label: string;
  href: string;
  icon: string;
}

/** Tracés Material Icons (24×24), inclus ici pour ne dépendre d'aucun jeu d'icônes du socle. */
const ICONS = {
  home: 'M3 13h8V3H3v10zm0 8h8v-6H3v6zm10 0h8V11h-8v10zm0-18v6h8V3h-8z',
  calls:
    'M18 11v2h4v-2h-4zm-2 6.61c.96.71 2.21 1.65 3.2 2.39.4-.53.8-1.07 1.2-1.6-.99-.74-2.24-1.68-3.2-2.4-.4.54-.8 1.08-1.2 1.61zM20.4 5.6c-.4-.53-.8-1.07-1.2-1.6-.99.74-2.24 1.68-3.2 2.4.4.53.8 1.07 1.2 1.6.96-.72 2.21-1.65 3.2-2.4zM4 9c-1.1 0-2 .9-2 2v2c0 1.1.9 2 2 2h1v4h2v-4h1l5 3V6L8 9H4zm11.5 3c0-1.33-.58-2.53-1.5-3.35v6.69c.92-.81 1.5-2.01 1.5-3.34z',
  events:
    'M14 10H3v2h11v-2zm0-4H3v2h11V6zM3 16h7v-2H3v2zm11.41 6L17 19.41 19.59 22 21 20.59 18.41 18 21 15.41 19.59 14 17 16.59 14.41 14 13 15.41 15.59 18 13 20.59 14.41 22z',
  presences: 'M14 10H2v2h12v-2zm0-4H2v2h12V6zM2 16h8v-2H2v2zm19.5-4.5L23 13l-6.99 7-4.51-4.5L13 14l3.01 3 5.49-5.5z',
  incidents:
    'M10 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm0 2c-2.67 0-8 1.34-8 4v2h16v-2c0-2.66-5.33-4-8-4zm9-7h2v6h-2zm0 8h2v2h-2z',
  massmailing:
    'M20 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2zm0 4l-8 5-8-5V6l8 5 8-5v2z',
  statistics: 'M5 9.2h3V19H5V9.2zM10.6 5h2.8v14h-2.8V5zm5.6 8H19v6h-2.8v-6z',
} as const;

/** Entrée active d'après l'adresse : module (premier segment du chemin) puis écran (fragment). */
function activeId(): string {
  const app = window.location.pathname.split('/')[1] ?? '';
  const screen = (window.location.hash.replace(/^#\/?/, '').split(/[/?]/)[0] ?? '');
  if (app === 'incidents') return 'incidents';
  if (app === 'massmailing') return 'massmailing';
  if (app === 'statistics-presences') return 'statistics';
  if (app !== 'presences') return '';
  if (screen === 'registre' || screen === 'appels' || screen === 'registre-mensuel') return 'calls';
  if (['regularisation', 'alertes', 'declarations', 'dispenses', 'absences-collectives', 'absences', 'absences-prevues', 'calendrier'].includes(screen)) return 'events';
  if (screen === 'presences-saisies') return 'presences';
  return 'home';
}

const CSS = `
.vsco-rail{flex:0 0 80px;display:flex;flex-direction:column;justify-content:center;gap:4px;background:#fff;box-shadow:2px 0 6px rgba(0,0,0,.08);padding:8px 0;overflow-y:auto}
.vsco-rail a{display:flex;flex-direction:column;align-items:center;gap:2px;padding:8px 2px;color:#4a4a4a;text-decoration:none;font-size:12px;line-height:1.2;text-align:center;border-left:4px solid transparent}
.vsco-rail a:hover,.vsco-rail a:focus-visible{background:#eef3f8;color:#243242}
.vsco-rail a[aria-current="page"]{border-left-color:#ffb600;color:#243242;font-weight:700}
.vsco-rail svg{width:24px;height:24px;fill:currentColor}
@media (max-width:768px){
.vsco-body{flex-direction:column}
.vsco-rail{flex:0 0 auto;flex-direction:row;justify-content:flex-start;overflow-x:auto;box-shadow:0 2px 6px rgba(0,0,0,.08);padding:0 8px}
.vsco-rail a{flex:0 0 auto;min-width:72px;border-left:0;border-bottom:4px solid transparent}
.vsco-rail a[aria-current="page"]{border-bottom-color:#ffb600}
}
@media print{.vsco-rail{display:none}}
`;

/**
 * Rail de navigation entre les modules de vie scolaire. Rien n'est affiché tant que les droits ne sont pas lus,
 * ni pour un élève ou un parent (ils n'ont que leur propre suivi), ni s'il ne reste qu'une seule destination.
 */
export function ViescoNav() {
  const { user } = useEdificeClient();
  const rights = useHasWorkflow(WORKFLOWS) as Record<string, boolean> | undefined;
  const [active, setActive] = useState(activeId);

  // Le routeur à hachage ne recharge pas la page : l'entrée active suit le fragment.
  useEffect(() => {
    const sync = () => setActive(activeId());
    window.addEventListener('hashchange', sync);
    return () => window.removeEventListener('hashchange', sync);
  }, []);

  if (!rights || user?.type === 'ELEVE' || user?.type === 'PERSRELELEVE') return null;
  const has = (k: Key) => rights[W[k]] === true;

  // « Événements » ouvre le premier écran autorisé du groupe (liste des événements, alertes, déclarations…).
  const eventsTarget = has('readEvent')
    ? 'regularisation'
    : has('widgetAlerts')
      ? 'alertes'
      : has('manageStatements') || has('manageStatementsRestricted')
        ? 'declarations'
        : has('readExemption') || has('readExemptionRestricted')
          ? 'dispenses'
          : has('manageCollectiveAbsences')
            ? 'absences-collectives'
            : null;

  const entries: (Entry | false)[] = [
    has('presences') && { id: 'home', label: 'Accueil', href: '/presences#/', icon: ICONS.home },
    has('presences') && has('readRegister') && { id: 'calls', label: 'Appels', href: '/presences#/registre', icon: ICONS.calls },
    has('presences') && eventsTarget !== null && { id: 'events', label: 'Événements', href: `/presences#/${eventsTarget}`, icon: ICONS.events },
    has('presences') && (has('readPresences') || has('readPresenceRestricted')) && { id: 'presences', label: 'Présences', href: '/presences#/presences-saisies', icon: ICONS.presences },
    (has('incidents') || has('readPunishment') || has('readSanction')) && {
      id: 'incidents',
      label: 'Incidents',
      href: has('incidents') ? '/incidents#/' : '/incidents#/punitions',
      icon: ICONS.incidents,
    },
    has('massmailing') && { id: 'massmailing', label: 'Publipostage', href: '/massmailing#/', icon: ICONS.massmailing },
    has('statistics') && { id: 'statistics', label: 'Statistiques', href: '/statistics-presences#/', icon: ICONS.statistics },
  ];
  const shown = entries.filter((e): e is Entry => !!e);
  if (shown.length < 2) return null;

  return (
    <nav className="vsco-rail" aria-label="Modules de vie scolaire" data-viesco-nav>
      <style>{CSS}</style>
      {shown.map((e) => (
        <a key={e.id} href={e.href} aria-current={e.id === active ? 'page' : undefined} data-viesco-entry={e.id}>
          <svg viewBox="0 0 24 24" aria-hidden="true" focusable="false">
            <path d={e.icon} />
          </svg>
          <span>{e.label}</span>
        </a>
      ))}
    </nav>
  );
}

export default ViescoNav;
