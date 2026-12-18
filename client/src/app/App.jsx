import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import AppShell from './AppShell.jsx';
import OrdersPage from '../features/orders/OrdersPage.jsx';
import AuditPage from '../features/audit/AuditPage.jsx';
import LaboratoryPage from '../features/demonstrations/LaboratoryPage.jsx';
import AuthPage from '../features/auth/AuthPage.jsx';
import ProfilePage from '../features/auth/ProfilePage.jsx';
import LoginPage from '../features/auth/LoginPage.jsx';
import { AuthProvider } from '../features/auth/AuthContext.jsx';
import { useAuth } from '../features/auth/useAuth.js';
import styles from './App.module.css';

function EmptyPage({ title, description }) {
  return (
    <section className={styles.page} aria-labelledby="page-title">
      <h1 id="page-title">{title}</h1>
      <p className={styles.emptyState}>{description}</p>
    </section>
  );
}

function SessionGate() {
  const { authenticated, loading } = useAuth();
  const location = useLocation();

  if (loading) {
    return (
      <div className={styles.loadingStage} role="status" aria-live="polite">
        <div className={styles.loadingPill}>Verificando sesión…</div>
      </div>
    );
  }

  if (!authenticated) {
    const query = location.search && (location.search.includes('authError') || location.search.includes('loggedOut'))
      ? location.search
      : '';
    const isLoginPath = location.pathname === '/login' || location.pathname === '/';
    return (
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route
          path="*"
          element={(
            <Navigate
              to={`/login${query}`}
              replace
              state={isLoginPath ? undefined : { from: location.pathname }}
            />
          )}
        />
      </Routes>
    );
  }

  return (
    <AppShell>
      <Routes>
        <Route path="/" element={<Navigate to="/orders" replace />} />
        <Route path="/login" element={<Navigate to="/orders" replace />} />
        <Route path="/orders" element={<OrdersPage />} />
        <Route path="/audit" element={<AuditPage />} />
        <Route path="/laboratory" element={<LaboratoryPage />} />
        <Route path="/security" element={<AuthPage />} />
        <Route path="/profile" element={<ProfilePage />} />
        <Route
          path="*"
          element={(
            <EmptyPage
              title="Página no encontrada"
              description="La dirección no corresponde a una sección disponible."
            />
          )}
        />
      </Routes>
    </AppShell>
  );
}

export default function App() {
  return (
    <AuthProvider>
      <SessionGate />
    </AuthProvider>
  );
}
