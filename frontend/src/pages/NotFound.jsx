import { Link } from 'react-router-dom';

export default function NotFound() {
  return (
    <div className="full-center">
      <div className="empty">
        <h4 style={{ fontSize: 48 }}>404</h4>
        <p>This page doesn't exist.</p>
        <Link to="/dashboard" className="btn btn-primary" style={{ marginTop: 12 }}>Back to dashboard</Link>
      </div>
    </div>
  );
}
