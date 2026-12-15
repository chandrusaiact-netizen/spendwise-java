import { lazy, Suspense } from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import { ProtectedRoute, GuestRoute, RootRedirect, BootScreen } from './components/ProtectedRoute.jsx';
import AppLayout from './layouts/AppLayout.jsx';
import Login from './pages/Login.jsx';
import Register from './pages/Register.jsx';
import Welcome from './pages/Welcome.jsx';
import NotFound from './pages/NotFound.jsx';

// Pages are code-split so the first screen loads fast.
const Onboarding = lazy(() => import('./pages/Onboarding.jsx'));
const Dashboard = lazy(() => import('./pages/Dashboard.jsx'));
const Transactions = lazy(() => import('./pages/Transactions.jsx'));
const ImportStatement = lazy(() => import('./pages/ImportStatement.jsx'));
const LiveUpdates = lazy(() => import('./pages/LiveUpdates.jsx'));
const Budgets = lazy(() => import('./pages/Budgets.jsx'));
const Assistant = lazy(() => import('./pages/Assistant.jsx'));
const Subscriptions = lazy(() => import('./pages/Subscriptions.jsx'));
const Goals = lazy(() => import('./pages/Goals.jsx'));
const Insights = lazy(() => import('./pages/Insights.jsx'));
const Reports = lazy(() => import('./pages/Reports.jsx'));
const Settings = lazy(() => import('./pages/Settings.jsx'));

export default function App() {
  return (
    <Routes>
      <Route element={<GuestRoute />}>
        <Route path="/welcome" element={<Welcome />} />
        <Route path="/login" element={<Login />} />
        <Route path="/register" element={<Register />} />
      </Route>
      <Route element={<ProtectedRoute />}>
        <Route
          path="/onboarding"
          element={
            <Suspense fallback={<BootScreen />}>
              <Onboarding />
            </Suspense>
          }
        />
        <Route element={<AppLayout />}>
          <Route path="/dashboard" element={<Dashboard />} />
          <Route path="/transactions" element={<Transactions />} />
          <Route path="/import" element={<ImportStatement />} />
          <Route path="/live" element={<LiveUpdates />} />
          <Route path="/budgets" element={<Budgets />} />
          <Route path="/assistant" element={<Assistant />} />
          <Route path="/subscriptions" element={<Subscriptions />} />
          <Route path="/goals" element={<Goals />} />
          <Route path="/insights" element={<Insights />} />
          <Route path="/reports" element={<Reports />} />
          <Route path="/settings" element={<Settings />} />
          <Route path="/profile" element={<Navigate to="/settings" replace />} />
        </Route>
      </Route>
      <Route path="/" element={<RootRedirect />} />
      <Route path="*" element={<NotFound />} />
    </Routes>
  );
}
