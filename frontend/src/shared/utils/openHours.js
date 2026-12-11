/**
 * Weekly shop hours helpers shared by the owner editor and the customer shop view.
 * Day indexes follow the stored model: 0 = Monday … 6 = Sunday.
 */
export const DAY_LABELS = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];
export const DAY_SHORT = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];

export function scheduleDayIndex(date = new Date()) {
  const jsDay = date.getDay(); // 0 = Sunday … 6 = Saturday
  return (jsDay + 6) % 7;
}

export function formatClock(value) {
  const match = /^([01]\d|2[0-3]):([0-5]\d)$/.exec(String(value || ''));
  if (!match) return '';
  const hours = Number(match[1]);
  const minutes = match[2];
  const suffix = hours >= 12 ? 'PM' : 'AM';
  const hour12 = hours % 12 === 0 ? 12 : hours % 12;
  return `${hour12}:${minutes} ${suffix}`;
}

export function minutesOfDay(value) {
  const match = /^([01]\d|2[0-3]):([0-5]\d)$/.exec(String(value || ''));
  return match ? Number(match[1]) * 60 + Number(match[2]) : null;
}

export function normalizeSchedule(openHours) {
  const rows = Array.isArray(openHours) ? openHours : [];
  const byDay = new Map(rows.map((row) => [Number(row?.day), row]));
  return DAY_LABELS.map((label, day) => {
    const row = byDay.get(day);
    return {
      day,
      label,
      closed: row ? Boolean(row.closed) : true,
      open: row?.open || '08:00',
      close: row?.close || '17:00',
    };
  });
}

export function hasOpenHours(openHours) {
  return Array.isArray(openHours) && openHours.length > 0;
}

export function todayHours(openHours, date = new Date()) {
  if (!hasOpenHours(openHours)) return null;
  const day = scheduleDayIndex(date);
  return normalizeSchedule(openHours)[day];
}

export function weeklyHours(openHours) {
  return hasOpenHours(openHours) ? normalizeSchedule(openHours) : null;
}

/** Open / closed right now. Returns null when the shop has not published hours. */
export function shopOpenNow(openHours, date = new Date()) {
  const row = todayHours(openHours, date);
  if (!row || row.closed) return row ? false : null;
  const now = date.getHours() * 60 + date.getMinutes();
  const open = minutesOfDay(row.open);
  const close = minutesOfDay(row.close);
  if (open == null || close == null) return null;
  return now >= open && now < close;
}

export function todayLabel(openHours, date = new Date()) {
  const row = todayHours(openHours, date);
  if (!row) return 'Hours not set';
  if (row.closed) return 'Closed today';
  return `${formatClock(row.open)} \u2013 ${formatClock(row.close)}`;
}
