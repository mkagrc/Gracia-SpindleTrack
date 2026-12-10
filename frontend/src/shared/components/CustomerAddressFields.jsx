import { useState } from 'react';
import { LoaderCircle, MapPin } from 'lucide-react';
import { MunicipalityFields, TextField } from '@shared/components/AppPrimitives.jsx';
import { reverseGeocode } from '@shared/services/publicShopDirectory.js';
import { composeCustomerAddress, gpsAddressFields, gpsFailureMessage } from '@shared/utils/customerAddress.js';
import { DEFAULT_PROVINCE } from '@shared/utils/cebuMunicipalities.js';

export const EMPTY_CUSTOMER_ADDRESS = Object.freeze({
  street: '',
  municipality: '',
  province: DEFAULT_PROVINCE,
  gps: null,
  addressAtGps: null,
});

/**
 * Street/Barangay, Municipality/City, and Province fields with a
 * "Use my current location" button. The reverse geocoder is only called
 * on button click, never while typing.
 */
export default function CustomerAddressFields({ value, onChange, required = false, disabled = false }) {
  const [status, setStatus] = useState('');
  const [locating, setLocating] = useState(false);
  const current = { ...EMPTY_CUSTOMER_ADDRESS, ...(value || {}) };
  const update = (patch) => onChange({ ...current, ...patch });

  const useCurrentLocation = () => {
    if (!navigator.geolocation) {
      setStatus(gpsFailureMessage(0));
      return;
    }
    setLocating(true);
    setStatus('Requesting your location…');
    navigator.geolocation.getCurrentPosition(async (position) => {
      const gps = {
        latitude: Number(position.coords.latitude.toFixed(7)),
        longitude: Number(position.coords.longitude.toFixed(7)),
      };
      try {
        const result = await reverseGeocode({ lat: gps.latitude, lng: gps.longitude });
        const filled = gpsAddressFields(result);
        const next = { ...current, ...filled, gps };
        onChange({ ...next, addressAtGps: composeCustomerAddress(next) });
        setStatus('Address filled from your location. You can still edit it.');
      } catch {
        onChange({ ...current, gps, addressAtGps: null });
        setStatus('Location captured. Type your address so directions can be found when you save.');
      } finally {
        setLocating(false);
      }
    }, (reason) => {
      onChange({ ...current, gps: null, addressAtGps: null });
      setStatus(gpsFailureMessage(reason?.code));
      setLocating(false);
    }, { enableHighAccuracy: true, timeout: 10000 });
  };

  return (
    <div className="space-y-4">
      <TextField
        label="Street / Barangay"
        maxLength={160}
        placeholder="e.g. 12 Mabini St, Barangay Poblacion"
        value={current.street}
        onChange={(event) => update({ street: event.target.value })}
        disabled={disabled}
      />
      <MunicipalityFields
        municipality={current.municipality}
        province={current.province}
        onMunicipalityChange={(event) => update({ municipality: event.target.value })}
        onProvinceChange={(event) => update({ province: event.target.value })}
        required={required}
      />
      <div className="flex flex-wrap items-center gap-3">
        <button
          type="button"
          onClick={useCurrentLocation}
          disabled={disabled || locating}
          className="btn-secondary btn-sm"
        >
          {locating ? <LoaderCircle size={16} className="animate-spin" aria-hidden="true" /> : <MapPin size={16} aria-hidden="true" />}
          {locating ? 'Finding your location…' : 'Use my current location'}
        </button>
        <p role="status" aria-live="polite" className="text-xs text-slate-500">{status}</p>
      </div>
    </div>
  );
}
