import { NavLink, useNavigate } from 'react-router-dom';
import {
  ChevronRight,
  FlaskConical,
  LogOut,
  ReceiptText,
  ScrollText,
  ShieldCheck,
  Sparkles,
  UserRound,
} from 'lucide-react';
import { useAuth } from '../features/auth/useAuth.js';
import styles from './AppShell.module.css';

const links = [
  { to: '/orders', label: 'Órdenes', Icon: ReceiptText },
  { to: '/audit', label: 'Auditoría', Icon: ScrollText },
  { to: '/laboratory', label: 'Laboratorio', Icon: FlaskConical },
  { to: '/security', label: 'Seguridad', Icon: ShieldCheck },
  { to: '/profile', label: 'Perfil', Icon: UserRound },
];

export default function AppShell({ children }) {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  const handleLogout = async () => {
    await logout();
    navigate('/login?loggedOut=true', { replace: true });
  };

  const displayName = user?.name || user?.email || 'Sesión activa';
  const providerLabel = user?.provider || 'autenticado';
  const initials = displayName
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase())
    .join('') || 'U';

  return (
    <div className={styles.layout}>
      <a className={styles.skipLink} href="#main-content">Saltar al contenido</a>
      <aside className={styles.sidebar} aria-label="Navegación principal">
        <div className={styles.brand}>
          <span className={styles.brandMark} aria-hidden="true">
            <Sparkles size={18} strokeWidth={1.7} />
          </span>
          <div>
            <div className={styles.brandTitle}>Restaurant</div>
            <div className={styles.brandSub}>DBMS Studio</div>
          </div>
        </div>

        <nav className={styles.nav}>
          {links.map(({ to, label, Icon }) => (
            <NavLink
              key={to}
              to={to}
              className={({ isActive }) => `${styles.navLink} ${isActive ? styles.active : ''}`}
            >
              <span className={styles.iconPill} aria-hidden="true">
                <Icon size={18} strokeWidth={1.65} />
              </span>
              <span>{label}</span>
            </NavLink>
          ))}
        </nav>

        <div className={styles.userSection}>
          <NavLink
            to="/profile"
            className={({ isActive }) => `${styles.userCard} ${isActive ? styles.userCardActive : ''}`}
            aria-label="Ver mi perfil y autenticación federada"
          >
            {user?.picture ? (
              <img
                src={user.picture}
                alt={displayName}
                className={styles.avatarImg}
                referrerPolicy="no-referrer"
              />
            ) : (
              <span className={styles.avatar} aria-hidden="true">{initials}</span>
            )}
            <div className={styles.userMeta}>
              <strong className={styles.userName}>{displayName}</strong>
              <span className={styles.userProvider}>{providerLabel}</span>
            </div>
            <ChevronRight size={15} strokeWidth={1.7} className={styles.userChevron} aria-hidden="true" />
          </NavLink>
          <button type="button" className={styles.logoutButton} onClick={handleLogout}>
            <LogOut size={16} strokeWidth={1.7} aria-hidden="true" />
            <span>Cerrar sesión</span>
          </button>
        </div>
      </aside>
      <main id="main-content" className={styles.main} tabIndex="-1">{children}</main>
    </div>
  );
}
