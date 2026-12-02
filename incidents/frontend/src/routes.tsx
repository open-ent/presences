import { Navigate, RouteObject, createHashRouter, useLocation, useParams } from 'react-router-dom';

import { Incidents } from './screens/Incidents';
import { Punitions } from './screens/Punitions';
import { Root } from './screens/Root';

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
      { index: true, element: <Incidents /> },
      // Anciennes adresses AngularJS
      { path: 'incidents', element: <Legacy to="/" /> },
      { path: 'punishment/sanction', element: <Legacy to="/punitions" /> },
      { path: 'punitions', element: <Punitions /> },
    ],
  },
];

// Hash router : app servie sous `/incidents` (route serveur unique), routage dans le fragment. CCTP 51C.
export const router = createHashRouter(routes);
