/**
 * Address text + OpenStreetMap search + Leaflet pin picker.
 * Used by sign-up and the shared profile page; the pin is the location that
 * Get Directions later uses as the customer's starting point.
 */
import { useEffect, useState } from 'react';
import { LoaderCircle, MapPin, Search } from 'lucide-react';
import api, { apiErrorMessage } from '@shared/services/api.js';
import { LocationPickerWrapper } from '@shared/components/AppPrimitives.jsx';

export default function AddressPicker({
  address = '',
  latitude = null,
  longitude = null,
  onAddressChange,
  onLocationChange,
  id = 'address',
}) {
  const [query, setQuery] = useState(address || '');
  const [searching, setSearching] = useState(false);
  const [searchError, setSearchError] = useState('');

  useEffect(() => {
    setQuery(address || '');
  }, [address]);

  const search = async () => {
    const value = query.trim();
    if (value.length < 4) {
      setSearchError('Type at least 4 characters to search.');
      return;
    }
    setSearching(true);
    setSearchError('');
    try {
      const { data } = await api.get('/api/public/shops/geocode', { params: { q: value } });
      if (data?.latitude == null || data?.longitude == null) {
        setSearchError('No match found. Add a barangay or municipality and try again.');
        return;
      }
      const resolved = data.displayName || value;
      setQuery(resolved);
      onAddressChange?.(resolved);
      onLocationChange?.(Number(data.latitude), Number(data.longitude));
    } catch (reason) {
      setSearchError(apiErrorMessage(reason, 'Address search is unavailable right now. Pick the pin on the map instead.'));
    } finally {
      setSearching(false);
    }
  };

  const hasPin = latitude != null && longitude != null;

  return (
    <div>
      <label htmlFor={id} className="field-label">Address</label>
      <div className="mt-1.5 flex gap-2">
        <input
          id={id}
          value={query}
          onChange={(event) => {
            setQuery(event.target.value);
            setSearchError('');
            onAddressChange?.(event.target.value);
          }}
          onKeyDown={(event) => {
            if (event.key === 'Enter') {
              event.preventDefault();
              void search();
            }
          }}
          maxLength={500}
          placeholder="House no., street, barangay, municipality"
          autoComplete="street-address"
          className="field-input flex-1"
        />
        <button
          type="button"
          onClick={() => void search()}
          disabled={searching}
          className="btn-secondary min-h-11 shrink-0 px-4 text-sm"
        >
          {searching
            ? <LoaderCircle size={16} className="animate-spin" aria-hidden="true" />
            : <Search size={16} aria-hidden="true" />}
          {searching ? 'Searching…' : 'Search'}
        </button>
      </div>
      {searchError && <p role="alert" className="mt-1.5 text-xs font-medium text-rose-700">{searchError}</p>}
      <div className="mt-3">
        <LocationPickerWrapper lat={latitude} lng={longitude} onChange={onLocationChange} />
      </div>
      <p className="mt-2 flex items-center gap-1.5 text-xs text-slate-500">
        <MapPin size={13} aria-hidden="true" />
        {hasPin
          ? `Pin set at ${Number(latitude).toFixed(5)}, ${Number(longitude).toFixed(5)}. Drag or tap the map to adjust it.`
          : 'Tap the map or drag the pin to set your exact location.'}
      </p>
    </div>
  );
}
