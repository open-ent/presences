import {
  AppHeader,
  Breadcrumb,
  Layout,
  LoadingScreen,
  useEdificeClient,
} from '@open-ent/react';
import { NavLink, Outlet } from 'react-router-dom';
import { StructureSelect } from '../structure';
import { ViescoNav } from '../components/ViescoNav';

/** Gabarit commun : bandeau ENT (Layout + AppHeader + fil d'Ariane) + navigation + contenu. */
export function Root() {
  const { currentApp, init } = useEdificeClient();
  if (!init) return <LoadingScreen />;

  const tab = (to: string, label: string, end?: boolean) => (
    <NavLink to={to} end={end} className={({ isActive }) => `btn btn-${isActive ? 'primary' : 'secondary'}`}>{label}</NavLink>
  );

  return (
    <div className="d-flex flex-column vh-100">
      <Layout>
        <div className="d-print-none">
          <AppHeader>{currentApp && <Breadcrumb app={currentApp} />}</AppHeader>
        </div>
        <div className="d-flex flex-grow-1 overflow-hidden vsco-body">
        <ViescoNav />
        <div className="flex-grow-1 overflow-auto">
          <div className="container py-16">
            <StructureSelect />
            <nav className="btn-group mb-16" aria-label="Navigation publipostage">
              {tab('/', 'Publipostage', true)}
              {tab('/historique', 'Historique')}
            </nav>
            <Outlet />
          </div>
        </div>
        </div>
      </Layout>
    </div>
  );
}

export default Root;
