import { api } from '../api';
import { Field, Form, Options, State, date, label, num, text, today, useLoad } from '../ui';

interface Growing {
  harvests: { id: string; plantName: string; harvestedOn: string; weightGrams: number; estimatedValue: number | null; currency: string }[];
  expenses: { id: string; spentOn: string; category: string; amount: number; currency: string }[];
  soilTests: { id: string; testedOn: string; ph: number | null; advice: string }[];
  compost: { id: string; method: string; startedOn: string; inputKg: number; outputKg: number | null }[];
}

function totals(rows: { currency: string; value: number }[]) {
  const sums = new Map<string, number>();
  rows.forEach((r) => sums.set(r.currency, (sums.get(r.currency) ?? 0) + r.value));
  return [...sums].map(([c, v]) => `${c} ${v.toFixed(2)}`).join(', ') || '0';
}

export function GrowingSection({ gardenId, canEdit }: { gardenId: string; canEdit: boolean }) {
  const { data, error, reload } = useLoad(() => api<Growing>(`/gardens/${gardenId}/growing`), [gardenId]);
  const save = (path: string, body: unknown) => api(`/gardens/${gardenId}/${path}`, 'POST', body).then(reload);
  return (
    <section><h2>Harvest, costs, soil and compost</h2>
      <State data={data} error={error}>{() => {
        const d = data!;
        return (
          <>
            <div className="stats">
              <div><b>{(d.harvests.reduce((s, h) => s + h.weightGrams, 0) / 1000).toFixed(2)} kg</b><span>Harvested</span></div>
              <div><b className="small">{totals(d.expenses.map((e) => ({ currency: e.currency, value: e.amount })))}</b><span>Spent</span></div>
              <div><b className="small">{totals(d.harvests.filter((h) => h.estimatedValue != null).map((h) => ({ currency: h.currency, value: h.estimatedValue! })))}</b><span>Harvest value (your estimate)</span></div>
              <div><b>{d.compost.reduce((s, c) => s + c.inputKg, 0).toFixed(1)} kg</b><span>Waste composted</span></div>
            </div>
            <ul className="list">
              {d.harvests.slice(0, 10).map((h) => <li key={h.id}><small>{date(h.harvestedOn)} · {h.weightGrams} g from {h.plantName}</small></li>)}
              {d.expenses.slice(0, 10).map((e) => <li key={e.id}><small>{date(e.spentOn)} · {e.currency} {e.amount} on {label(e.category)}</small></li>)}
              {d.soilTests.map((s) => <li key={s.id}><small>{date(s.testedOn)} · pH {s.ph ?? '—'} · {s.advice}</small></li>)}
              {d.compost.map((c) => (
                <li key={c.id}><small>{date(c.startedOn)} · {label(c.method)} · {c.inputKg} kg in{c.outputKg != null ? `, ${c.outputKg} kg compost` : ''}</small>
                  {canEdit && c.outputKg == null && <button className="ghost" onClick={() => {
                    const kg = Number(prompt('How many kg of compost did it produce?'));
                    if (kg >= 0 && !Number.isNaN(kg)) save(`compost/${c.id}/finish`, { outputKg: kg, completedOn: today() });
                  }}>Finish</button>}</li>
              ))}
            </ul>
          </>
        );
      }}</State>
      {canEdit && (
        <>
          <details><summary>Add an expense</summary>
            <Form submit="Save expense" onSubmit={(v) => save('expenses', { spentOn: v.spentOn, category: v.category, amount: num(v.amount), note: text(v.note) })}>
              <div className="grid2"><Field label="Date"><input name="spentOn" type="date" defaultValue={today()} required /></Field>
                <Field label="Category"><select name="category"><Options values={['PLANTS', 'SEEDS', 'SOIL', 'POTS', 'TOOLS', 'WATER', 'OTHER']} /></select></Field>
                <Field label="Amount"><input name="amount" type="number" min="0.01" step="0.01" required /></Field>
                <Field label="Note"><input name="note" /></Field></div>
            </Form>
          </details>
          <details><summary>Add a soil test</summary>
            <Form submit="Save soil test" onSubmit={(v) => save('soil-tests', { testedOn: v.testedOn, ph: num(v.ph), nitrogen: num(v.nitrogen), phosphorus: num(v.phosphorus), potassium: num(v.potassium) })}>
              <div className="grid2"><Field label="Date"><input name="testedOn" type="date" defaultValue={today()} required /></Field>
                <Field label="pH"><input name="ph" type="number" min="0" max="14" step="0.1" /></Field>
                <Field label="Nitrogen"><input name="nitrogen" type="number" min="0" step="any" /></Field>
                <Field label="Phosphorus"><input name="phosphorus" type="number" min="0" step="any" /></Field>
                <Field label="Potassium"><input name="potassium" type="number" min="0" step="any" /></Field></div>
            </Form>
          </details>
          <details><summary>Start a compost batch</summary>
            <Form submit="Start batch" onSubmit={(v) => save('compost', { method: v.method, startedOn: v.startedOn, inputKg: num(v.inputKg) })}>
              <div className="grid2"><Field label="Method"><select name="method"><Options values={['COMPOST', 'VERMICOMPOST', 'LEAF', 'KITCHEN']} /></select></Field>
                <Field label="Started"><input name="startedOn" type="date" defaultValue={today()} required /></Field>
                <Field label="Material (kg)"><input name="inputKg" type="number" min="0.1" step="0.1" required /></Field></div>
            </Form>
          </details>
        </>
      )}
    </section>
  );
}
