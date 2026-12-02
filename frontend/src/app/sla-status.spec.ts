import { slaStatus } from './sla-status';

describe('estado del plazo SLA', () => {
  const due = '2026-12-01T12:00:00Z';

  it('distingue en plazo, vencido y cumplimiento según la fecha real', () => {
    expect(slaStatus(due, null, Date.parse('2026-12-01T11:59:00Z'))).toBe('En plazo');
    expect(slaStatus(due, null, Date.parse('2026-12-01T12:01:00Z'))).toBe('Vencido');
    expect(slaStatus(due, '2026-12-01T12:00:00Z', Date.parse('2026-12-02T00:00:00Z'))).toBe(
      'Cumplido a tiempo',
    );
    expect(slaStatus(due, '2026-12-01T12:01:00Z', Date.parse('2026-12-01T11:00:00Z'))).toBe(
      'Cumplido fuera de plazo',
    );
  });
});
