import { useCallback, useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Bell, AlertTriangle, CalendarClock, Target, FileBarChart, Info, CheckCheck } from 'lucide-react';
import { notificationsApi } from '../services/api.js';
import { timeAgo } from '../utils/format.js';
import { Spinner } from './ui.jsx';

const ICONS = {
  budget_warning: [AlertTriangle, 'tone-warn'],
  budget_exceeded: [AlertTriangle, 'tone-neg'],
  subscription_due: [CalendarClock, 'tone-info'],
  goal_milestone: [Target, 'tone-pos'],
  summary: [FileBarChart, 'tone-accent'],
  system: [Info, 'tone-info'],
};

export default function NotificationBell() {
  const [open, setOpen] = useState(false);
  const [items, setItems] = useState([]);
  const [unread, setUnread] = useState(0);
  const [loading, setLoading] = useState(false);
  const ref = useRef(null);
  const navigate = useNavigate();

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const r = await notificationsApi.list({ limit: 15 });
      setItems(r.data);
      setUnread(r.meta.unread);
    } catch {
      /* non-critical */
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
    const t = setInterval(load, 60000);
    const onChange = () => load();
    window.addEventListener('data:changed', onChange);
    window.addEventListener('data:live', onChange);
    return () => {
      clearInterval(t);
      window.removeEventListener('data:changed', onChange);
      window.removeEventListener('data:live', onChange);
    };
  }, [load]);

  useEffect(() => {
    const close = (e) => ref.current && !ref.current.contains(e.target) && setOpen(false);
    document.addEventListener('mousedown', close);
    return () => document.removeEventListener('mousedown', close);
  }, []);

  async function openItem(n) {
    if (!n.isRead) {
      setItems((xs) => xs.map((x) => (x._id === n._id ? { ...x, isRead: true } : x)));
      setUnread((u) => Math.max(0, u - 1));
      notificationsApi.markRead(n._id).catch(() => {});
    }
    if (n.link) {
      setOpen(false);
      navigate(n.link);
    }
  }

  async function markAll() {
    await notificationsApi.markAllRead();
    setItems((xs) => xs.map((x) => ({ ...x, isRead: true })));
    setUnread(0);
  }

  return (
    <div style={{ position: 'relative' }} ref={ref}>
      <button className="icon-btn" aria-label={`Notifications${unread ? `, ${unread} unread` : ''}`} onClick={() => { setOpen((o) => !o); if (!open) load(); }}>
        <Bell size={19} />
        {unread > 0 && <span className="dot">{unread > 9 ? '9+' : unread}</span>}
      </button>
      {open && (
        <div className="dropdown">
          <div className="dropdown-header">
            <b>Notifications</b>
            {unread > 0 && (
              <button className="btn btn-ghost btn-sm" onClick={markAll}>
                <CheckCheck size={15} /> Mark all read
              </button>
            )}
          </div>
          <div style={{ maxHeight: 420, overflowY: 'auto' }}>
            {loading && !items.length && (
              <div className="center">
                <Spinner />
              </div>
            )}
            {!loading && !items.length && <div className="empty">You're all caught up.</div>}
            {items.map((n) => {
              const [I, tone] = ICONS[n.type] || ICONS.system;
              return (
                <div key={n._id} className={`notif ${n.isRead ? '' : 'unread'}`} onClick={() => openItem(n)} role="button" tabIndex={0} onKeyDown={(e) => e.key === 'Enter' && openItem(n)}>
                  <span className={`stat-icon ${tone}`} style={{ width: 32, height: 32 }}>
                    <I size={16} />
                  </span>
                  <div style={{ minWidth: 0 }}>
                    <div className="t">{n.title}</div>
                    <div className="m">{n.message}</div>
                    <div className="time">{timeAgo(n.createdAt)}</div>
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      )}
    </div>
  );
}
