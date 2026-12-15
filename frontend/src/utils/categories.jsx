import {
  Briefcase, Laptop, Building2, TrendingUp, Wallet, UtensilsCrossed, Car, ShoppingBag, GraduationCap,
  Clapperboard, HeartPulse, Home, Receipt, Plane, CircleDollarSign, Tag,
} from 'lucide-react';

const MAP = {
  Salary: [Briefcase, '#059669'],
  Freelance: [Laptop, '#0891b2'],
  Business: [Building2, '#4f46e5'],
  Investments: [TrendingUp, '#7c3aed'],
  'Other Income': [Wallet, '#0d9488'],
  Food: [UtensilsCrossed, '#ea580c'],
  Transportation: [Car, '#2563eb'],
  Shopping: [ShoppingBag, '#db2777'],
  Education: [GraduationCap, '#7c3aed'],
  Entertainment: [Clapperboard, '#c026d3'],
  Healthcare: [HeartPulse, '#dc2626'],
  Rent: [Home, '#0f766e'],
  Bills: [Receipt, '#ca8a04'],
  Travel: [Plane, '#0284c7'],
  'Other Expenses': [CircleDollarSign, '#64748b'],
};

/** Colour palette for charts (validated for contrast on light and dark). */
export const CHART_COLORS = ['#b4003b', '#f5a524', '#0b9467', '#6d5dfc', '#ef6f8f', '#1f9bd1', '#8a4b2a', '#d65db1', '#7a8c3c', '#8b7f86'];

export function categoryColor(name, i = 0) {
  return MAP[name]?.[1] || CHART_COLORS[i % CHART_COLORS.length];
}

export function CategoryIcon({ name, size = 18 }) {
  const [Icon, color] = MAP[name] || [Tag, '#64748b'];
  return (
    <span className="cat-icon" style={{ background: `${color}1f`, color }}>
      <Icon size={size} />
    </span>
  );
}
