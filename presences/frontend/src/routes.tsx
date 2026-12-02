import { Navigate, RouteObject, createHashRouter, useLocation, useParams } from 'react-router-dom';

import { AbsencesPrevues } from './screens/AbsencesPrevues';
import { AbsencesCollectives } from './screens/AbsencesCollectives';
import { Alertes } from './screens/Alertes';
import { Absences } from './screens/Absences';
import { Dashboard } from './screens/Dashboard';
import { Declarations } from './screens/Declarations';
import { CalendrierEleve } from './screens/CalendrierEleve';
import { Dispenses } from './screens/Dispenses';
import { Regularisation } from './screens/Regularisation';
import { RegistreMensuel } from './screens/RegistreMensuel';
import { PresencesSaisies } from './screens/PresencesSaisies';
import { ListeAppels } from './screens/ListeAppels';
import { Registre } from './screens/Registre';
import { Root } from './screens/Root';
import { Guard } from './components/Guard';
import { Home } from './screens/Home';

/**
 * Ancienne adresse AngularJS (favori, lien d'une notification) → écran React équivalent, recherche conservée.
 * Ex. `/incidents#/punishment/sanction?mementoStudentId=…` → `/incidents#/punitions?mementoStudentId=…`.
 */
function Legacy({ to }: { to: string }) {
  const { search } = useLocation();
  const { studentId } = useParams();
  return <Navigate to={{ pathname: to.replace(':studentId', studentId ?? ''), search }} replace />;
}

export const routes: RouteObject[] = [
  {
    path: '/',
    element: <Root />,
    children: [
      { index: true, element: <Home /> },
      { path: 'registre', element: <Guard right="readRegister"><Registre /></Guard> },
      { path: 'appels', element: <Guard right="readRegister"><ListeAppels /></Guard> },
      { path: 'presences-saisies', element: <Guard right="presencesList"><PresencesSaisies /></Guard> },
      { path: 'calendrier', element: <Guard right="calendar"><CalendrierEleve /></Guard> },
      { path: 'calendrier/:studentId', element: <Guard right="calendar"><CalendrierEleve /></Guard> },
      { path: 'registre-mensuel', element: <Guard right="registry"><RegistreMensuel /></Guard> },
      { path: 'absences', element: <Guard right="absences"><Absences /></Guard> },
      { path: 'regularisation', element: <Guard right="readEvent"><Regularisation /></Guard> },
      { path: 'absences-prevues', element: <Guard right="absences"><AbsencesPrevues /></Guard> },
      { path: 'absences-collectives', element: <Guard right="collectiveAbsences"><AbsencesCollectives /></Guard> },
      { path: 'alertes', element: <Guard right="widgetAlerts"><Alertes /></Guard> },
      { path: 'declarations', element: <Guard right="statements"><Declarations /></Guard> },
      { path: 'dispenses', element: <Guard right="readExemption"><Dispenses /></Guard> },
      // Anciennes adresses AngularJS
      { path: 'dashboard', element: <Legacy to="/" /> },
      { path: 'registers', element: <Legacy to="/registre" /> },
      { path: 'registers/:id', element: <Legacy to="/registre" /> },
      { path: 'events', element: <Legacy to="/regularisation" /> },
      { path: 'alerts', element: <Legacy to="/alertes" /> },
      { path: 'exemptions', element: <Legacy to="/dispenses" /> },
      { path: 'collective-absences', element: <Legacy to="/absences-collectives" /> },
      { path: 'planned-absences', element: <Legacy to="/absences-prevues" /> },
      { path: 'presences', element: <Legacy to="/presences-saisies" /> },
      { path: 'registry', element: <Legacy to="/registre-mensuel" /> },
      { path: 'statements-absences', element: <Legacy to="/declarations" /> },
      { path: 'calendar/:studentId', element: <Legacy to="/calendrier/:studentId" /> },
      { path: 'parametrage', element: <Guard right="absences"><Dashboard /></Guard> },
    ],
  },
];

// Hash router : app servie sous `/presences` (route serveur unique), routage dans le fragment. CCTP 51C.
export const router = createHashRouter(routes);
