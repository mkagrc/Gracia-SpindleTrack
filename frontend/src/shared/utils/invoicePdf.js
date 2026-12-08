import { formatDateTime, formatOrderPaymentMethod, formatPaidAt, formatPaymentStatus } from '@shared/utils/formatters.js';
import { billedWeightNote, billingTypeBadgeLabel, capacityLabel, formatActualWeight, minimumLabel, normalizeBillingType } from '@shared/utils/orderPricing.js';
import { formatLineQuantity } from '@shared/components/InvoiceSection.jsx';

const PAGE_WIDTH = 595.28;
const PAGE_HEIGHT = 841.89;
const LEFT = 40;
const RIGHT = 555;
const DESC_WIDTH = 270;
const TOP = PAGE_HEIGHT - 50;
const BOTTOM = 50;

function ascii(value) {
  return String(value ?? '')
    .replace(/\u20B1/g, 'PHP ')
    .replace(/[\u2013\u2014]/g, '-')
    .replace(/[\u2018\u2019]/g, "'")
    .replace(/[\u201C\u201D]/g, '"')
    .replace(/\u2026/g, '...')
    .replace(/[^\x20-\x7E]/g, '');
}

function escapeText(value) {
  return ascii(value).replace(/\\/g, '\\\\').replace(/\(/g, '\\(').replace(/\)/g, '\\)');
}

function money(value) {
  const number = Number(value);
  return Number.isFinite(number)
    ? `PHP ${number.toLocaleString('en-PH', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
    : '-';
}

const approxWidth = (value, size) => ascii(value).length * size * 0.5;

function text(x, y, size, bold, value) {
  return `BT /${bold ? 'F2' : 'F1'} ${size} Tf 1 0 0 1 ${x.toFixed(2)} ${y.toFixed(2)} Tm (${escapeText(value)}) Tj ET\n`;
}

function textRight(right, y, size, bold, value) {
  return text(right - approxWidth(value, size), y, size, bold, value);
}

function rule(y) {
  return `0.6 w ${LEFT} ${y.toFixed(2)} m ${RIGHT} ${y.toFixed(2)} l S\n`;
}

function wrap(value, maxChars) {
  const words = ascii(value).split(/\s+/).filter(Boolean);
  const lines = [];
  let current = '';
  for (const word of words) {
    const next = current ? `${current} ${word}` : word;
    if (next.length > maxChars && current) {
      lines.push(current);
      current = word;
    } else {
      current = next;
    }
  }
  if (current) lines.push(current);
  return lines.length ? lines : [''];
}

function buildPages(invoice) {
  const pages = [''];
  let content = pages[0];
  let y = TOP;
  const add = (fragment) => { content += fragment; pages[pages.length - 1] = content; };
  const ensure = (needed) => {
    if (y - needed < BOTTOM) {
      pages.push('');
      content = '';
      y = TOP;
    }
  };

  const service = invoice.service || {};
  const type = normalizeBillingType(service);
  const minimumNote = billedWeightNote(invoice);
  const billedQuantity = minimumNote && invoice.billedWeightKg != null ? invoice.billedWeightKg : invoice.quantity;
  const qtyOrder = {
    ...invoice,
    quantity: billedQuantity,
    quantityUnit: invoice.quantityUnit,
    unit: invoice.quantityUnit,
    service,
    billingType: service.billingType || type,
    actualWeightKg: invoice.actualWeightKg,
  };
  const badge = billingTypeBadgeLabel(qtyOrder);
  const lineQty = formatLineQuantity(type, billedQuantity, invoice.quantityUnit);
  const actualWeight = minimumNote ? '' : formatActualWeight(qtyOrder);
  const serviceInfo = type === 'PER_LOAD' ? capacityLabel(service.capacityKg) : type === 'PER_KG' ? minimumLabel(service.minimumKg) : '';
  const status = invoice.paymentStatus || 'UNPAID';
  const method = formatOrderPaymentMethod(invoice, invoice.paymentMethod);

  add(text(LEFT, y, 16, true, invoice.shopName || 'Laundry shop'));
  add(textRight(RIGHT, y, 12, true, 'INVOICE'));
  y -= 22;
  add(text(LEFT, y, 11, true, invoice.orderCode || ''));
  y -= 15;
  if (invoice.shopContactNumber) {
    add(text(LEFT, y, 9.5, false, invoice.shopContactNumber));
    y -= 13;
  }
  add(text(LEFT, y, 9.5, false, `Created ${formatDateTime(invoice.createdAt)}`));
  y -= 10;
  add(rule(y));
  y -= 18;
  add(text(LEFT, y, 8, true, 'BILLED TO'));
  y -= 13;
  add(text(LEFT, y, 10.5, true, invoice.customerName || 'Customer'));
  y -= 22;

  const headerY = y;
  add(text(LEFT, headerY, 8, true, 'DESCRIPTION'));
  add(textRight(330, headerY, 8, true, 'QTY'));
  add(textRight(430, headerY, 8, true, 'UNIT PRICE'));
  add(textRight(RIGHT, headerY, 8, true, 'AMOUNT'));
  y -= 8;
  add(rule(y));
  y -= 14;

  const description = [service.name || invoice.serviceName || 'Laundry service'];
  const details = [service.category || 'Other', badge, serviceInfo && serviceInfo !== '\u2014' ? serviceInfo : ''].filter(Boolean);
  if (details.length) description.push(details.join(' - '));
  if (minimumNote) description.push(minimumNote);
  else if (actualWeight) description.push(`${actualWeight} (not billed)`);

  const drawRow = (lines, qty, unitPrice, amount) => {
    const wrapped = lines.flatMap((line) => wrap(line, 46));
    ensure(wrapped.length * 12 + 12);
    wrapped.forEach((line, index) => {
      add(text(LEFT, y - index * 12, index === 0 ? 9.5 : 8.5, index === 0, line));
    });
    add(textRight(330, y - 2, 9, false, qty));
    add(textRight(430, y - 2, 9, false, unitPrice));
    add(textRight(RIGHT, y - 2, 9, true, amount));
    y -= wrapped.length * 12 + 7;
    add(rule(y));
    y -= 11;
  };

  drawRow(description, lineQty, service.unitPrice == null ? '-' : money(service.unitPrice), money(invoice.serviceSubtotal));
  for (const item of invoice.addOns || []) {
    drawRow(
      [item.name || 'Add-on', `Add-on - per ${item.unit || 'unit'}`],
      `${item.quantity} ${item.unit || ''}`.trim(),
      money(item.unitPrice),
      money(item.lineTotal),
    );
  }

  ensure(90);
  y -= 4;
  const totalRow = (label, value, bold = false) => {
    add(text(455, y, bold ? 11 : 9.5, bold, label));
    add(textRight(RIGHT, y, bold ? 11 : 9.5, bold, value));
    y -= bold ? 17 : 14;
  };
  totalRow('Service', money(invoice.serviceSubtotal));
  totalRow('Add-ons', money(invoice.addOnsSubtotal));
  add(rule(y + 7));
  totalRow('Total', money(invoice.total), true);

  ensure(96);
  y -= 6;
  add(rule(y));
  y -= 16;
  add(text(LEFT, y, 9, false, `Payment method: ${method}`));
  y -= 13;
  add(text(LEFT, y, 9, false, `Payment status: ${formatPaymentStatus(status)}`));
  y -= 13;
  add(text(LEFT, y, 9, false, `Time paid: ${status === 'PAID' ? formatPaidAt(invoice.paidAt) : 'Not yet paid'}`));
  y -= 13;
  if (invoice.claimedAt) add(text(LEFT, y, 9, false, `Claimed: ${formatPaidAt(invoice.claimedAt)}`));

  return pages;
}

export function buildInvoicePdf(invoice) {
  const pages = buildPages(invoice);
  const objects = [
    '<< /Type /Catalog /Pages 2 0 R >>',
    `<< /Type /Pages /Kids [${pages.map((_, index) => `${5 + index * 2} 0 R`).join(' ')}] /Count ${pages.length} >>`,
    '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>',
    '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>',
  ];
  pages.forEach((stream) => {
    objects.push(`<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${PAGE_WIDTH} ${PAGE_HEIGHT}] `
      + '/Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> '
      + `/Contents ${objects.length + 2} 0 R >>`);
    objects.push(`<< /Length ${stream.length} >>\nstream\n${stream}endstream`);
  });

  let pdf = '%PDF-1.4\n';
  const offsets = [0];
  objects.forEach((body, index) => {
    offsets.push(pdf.length);
    pdf += `${index + 1} 0 obj\n${body}\nendobj\n`;
  });
  const xrefStart = pdf.length;
  pdf += `xref\n0 ${objects.length + 1}\n0000000000 65535 f \n`;
  for (let index = 1; index <= objects.length; index += 1) {
    pdf += `${String(offsets[index]).padStart(10, '0')} 00000 n \n`;
  }
  pdf += `trailer\n<< /Size ${objects.length + 1} /Root 1 0 R >>\nstartxref\n${xrefStart}\n%%EOF\n`;
  return pdf;
}

export function downloadInvoicePdf(invoice) {
  if (!invoice || typeof document === 'undefined') return;
  const code = ascii(invoice.orderCode || 'order').replace(/[^A-Za-z0-9-]+/g, '') || 'order';
  const blob = new Blob([buildInvoicePdf(invoice)], { type: 'application/pdf' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = `Invoice-${code}.pdf`;
  document.body.appendChild(link);
  link.click();
  link.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 0);
}
