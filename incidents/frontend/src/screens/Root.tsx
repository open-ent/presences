import {
  AppHeader,
  Breadcrumb,
  Layout,
  LoadingScreen,
  useEdificeClient,
} from '@open-ent/react';
import { NavLink, Outlet } from 'react-router-dom';
import { useSummonsLabel } from '../components/useSummonsLabel';
import { useRights } from '../rights';
import { StructureSelect } from '../structure';
import { isFamilyType } from '../summons';
import { ViescoNav } from '../components/ViescoNav';

/** Gabarit commun : bandeau ENT (Layout + AppHeader + fil d'Ariane) + navigation + contenu. */
export function Root() {
  const { currentApp, init, user } = useEdificeClient();
  const rights = useRights();
  const label = useSummonsLabel();
  if (!init) return <LoadingScreen />;

  // Un élève ou un responsable n'a que ses convocations : les autres écrans sont réservés au personnel.
  const family = isFamilyType(user?.type);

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
            {!family && <StructureSelect />}
            <nav className="btn-group mb-16" aria-label="Navigation incidents">
              {family ? tab('/mes-convocations', label('family.title')) : (
                <>
                  {tab('/', 'Incidents', true)}
                  {tab('/punitions', 'Punitions')}
                  {(rights.createPunishment || rights.createSanction) && tab('/convocations', label('title'))}
                </>
              )}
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
