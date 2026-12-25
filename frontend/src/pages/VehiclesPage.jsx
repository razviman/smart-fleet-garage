import { useEffect, useState } from 'react'
import { api } from '../api'
import { Button, Card, ErrorBox, Field, Select, UrgencyBadge } from '../components/ui'

const EMPTY_VEHICLE = { vin: '', brand: '', model: '', color: '', year: '', fuelType: 'DIESEL', engineCode: '', currentMileage: '' }
const FUEL = ['DIESEL', 'PETROL', 'HYBRID', 'ELECTRIC', 'LPG'].map((f) => ({ value: f, label: f }))

export default function VehiclesPage({ onAskAssistant }) {
  const [vehicles, setVehicles] = useState([])
  const [selected, setSelected] = useState(null)
  const [showForm, setShowForm] = useState(false)
  const [error, setError] = useState(null)

  async function load() {
    try {
      setVehicles(await api('/api/vehicles'))
    } catch (err) {
      setError(err.message)
    }
  }

  useEffect(() => { load() }, [])

  return (
    <div className="grid gap-6 lg:grid-cols-[1fr_1.3fr]">
      <Card
        title="My vehicles"
        actions={<Button variant="secondary" onClick={() => setShowForm(!showForm)}>{showForm ? 'Cancel' : '+ Add vehicle'}</Button>}
      >
        <ErrorBox error={error} />
        {showForm && (
          <VehicleForm onCreated={(v) => { setShowForm(false); load(); setSelected(v) }} />
        )}
        {vehicles.length === 0 && !showForm && (
          <p className="text-sm text-slate-500">No vehicles yet. Add your first one.</p>
        )}
        <ul className="space-y-2">
          {vehicles.map((v) => (
            <li key={v.id}>
              <button
                onClick={() => setSelected(v)}
                className={`w-full rounded-lg border px-4 py-3 text-left transition ${
                  selected?.id === v.id ? 'border-indigo-400 bg-indigo-50' : 'border-slate-200 hover:bg-slate-50'
                }`}
              >
                <div className="font-medium text-slate-900">{v.brand} {v.model} <span className="text-slate-500">({v.year})</span></div>
                <div className="text-xs text-slate-500">
                  {v.fuelType} · {v.engineCode} · {v.currentMileage?.toLocaleString()} km · VIN {v.vin}
                </div>
              </button>
            </li>
          ))}
        </ul>
      </Card>

      {selected
        ? <VehicleDetails key={selected.id} vehicle={selected} onAskAssistant={onAskAssistant} />
        : <Card><p className="text-sm text-slate-500">Select a vehicle to see its maintenance history.</p></Card>}
    </div>
  )
}

function VehicleForm({ onCreated }) {
  const [form, setForm] = useState(EMPTY_VEHICLE)
  const [error, setError] = useState(null)
  const update = (key) => (e) => setForm({ ...form, [key]: e.target.value })

  async function submit(e) {
    e.preventDefault()
    setError(null)
    try {
      const created = await api('/api/vehicles', {
        method: 'POST',
        body: { ...form, year: Number(form.year), currentMileage: Number(form.currentMileage) },
      })
      onCreated(created)
    } catch (err) {
      setError(err.message)
    }
  }

  return (
    <form onSubmit={submit} className="mb-4 grid grid-cols-2 gap-3 rounded-lg bg-slate-50 p-4">
      <Field label="VIN" value={form.vin} onChange={update('vin')} maxLength={17} required className="col-span-2" />
      <Field label="Brand" value={form.brand} onChange={update('brand')} required />
      <Field label="Model" value={form.model} onChange={update('model')} required />
      <Field label="Year" type="number" value={form.year} onChange={update('year')} required />
      <Field label="Color" value={form.color} onChange={update('color')} required />
      <Select label="Fuel" options={FUEL} value={form.fuelType} onChange={update('fuelType')} />
      <Field label="Engine code" value={form.engineCode} onChange={update('engineCode')} required />
      <Field label="Mileage (km)" type="number" value={form.currentMileage} onChange={update('currentMileage')} required className="col-span-2" />
      <div className="col-span-2"><ErrorBox error={error} /></div>
      <Button type="submit" className="col-span-2">Save vehicle</Button>
    </form>
  )
}

const EMPTY_RECORD = { title: '', description: '', status: 'DONE', urgencyLevel: 'LOW', mileageAtMaintenance: '', cost: '', date: '' }
const STATUS = ['SCHEDULED', 'IN_PROGRESS', 'DONE'].map((s) => ({ value: s, label: s }))
const URGENCY = ['LOW', 'MEDIUM', 'CRITICAL'].map((s) => ({ value: s, label: s }))

function VehicleDetails({ vehicle, onAskAssistant }) {
  const [records, setRecords] = useState([])
  const [form, setForm] = useState({ ...EMPTY_RECORD, mileageAtMaintenance: vehicle.currentMileage })
  const [showForm, setShowForm] = useState(false)
  const [error, setError] = useState(null)
  const update = (key) => (e) => setForm({ ...form, [key]: e.target.value })

  async function load() {
    try {
      setRecords(await api(`/api/maintenance-records?vehicleId=${vehicle.id}`))
    } catch (err) {
      setError(err.message)
    }
  }

  useEffect(() => { load() }, [vehicle.id])

  async function submit(e) {
    e.preventDefault()
    setError(null)
    try {
      await api('/api/maintenance-records', {
        method: 'POST',
        body: {
          ...form,
          vehicleId: vehicle.id,
          mileageAtMaintenance: Number(form.mileageAtMaintenance),
          cost: form.cost === '' ? null : Number(form.cost),
          date: `${form.date}T09:00:00`,
        },
      })
      setShowForm(false)
      setForm({ ...EMPTY_RECORD, mileageAtMaintenance: vehicle.currentMileage })
      load()
    } catch (err) {
      setError(err.message)
    }
  }

  return (
    <Card
      title={`${vehicle.brand} ${vehicle.model}`}
      actions={
        <div className="flex gap-2">
          <Button variant="secondary" onClick={() => setShowForm(!showForm)}>{showForm ? 'Cancel' : '+ Service record'}</Button>
          <Button onClick={() => onAskAssistant(vehicle)}>Ask the assistant</Button>
        </div>
      }
    >
      <ErrorBox error={error} />
      {showForm && (
        <form onSubmit={submit} className="mb-4 grid grid-cols-2 gap-3 rounded-lg bg-slate-50 p-4">
          <Field label="Title" value={form.title} onChange={update('title')} required className="col-span-2" placeholder="Oil change" />
          <Field label="Description" value={form.description} onChange={update('description')} required className="col-span-2" />
          <Select label="Status" options={STATUS} value={form.status} onChange={update('status')} />
          <Select label="Urgency" options={URGENCY} value={form.urgencyLevel} onChange={update('urgencyLevel')} />
          <Field label="Date" type="date" value={form.date} onChange={update('date')} required />
          <Field label="Mileage (km)" type="number" value={form.mileageAtMaintenance} onChange={update('mileageAtMaintenance')} required />
          <Field label="Cost (RON)" type="number" step="0.01" value={form.cost} onChange={update('cost')} className="col-span-2" />
          <Button type="submit" className="col-span-2">Save record</Button>
        </form>
      )}

      <h3 className="mb-2 text-sm font-semibold uppercase tracking-wide text-slate-500">Maintenance history</h3>
      {records.length === 0 && <p className="text-sm text-slate-500">No service records yet.</p>}
      <ol className="space-y-3">
        {records.map((r) => (
          <li key={r.id} className="rounded-lg border border-slate-200 p-3">
            <div className="flex items-center justify-between gap-2">
              <span className="font-medium text-slate-900">{r.title}</span>
              <UrgencyBadge level={r.urgencyLevel} />
            </div>
            <p className="mt-1 text-sm text-slate-600">{r.description}</p>
            <p className="mt-2 text-xs text-slate-500">
              {r.date?.slice(0, 10)} · {r.mileageAtMaintenance?.toLocaleString()} km · {r.status}
              {r.cost != null && ` · ${r.cost} RON`}
            </p>
          </li>
        ))}
      </ol>
    </Card>
  )
}
