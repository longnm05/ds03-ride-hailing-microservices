// Bản đồ OpenStreetMap dùng Leaflet. Nếu không tải được Leaflet (mất mạng),
// các ô nhập tọa độ vẫn hoạt động bình thường.
const MAP_DEFAULT_CENTER = [10.7769, 106.7009];
const OSM_TILE_URL = 'https://tile.openstreetmap.org/{z}/{x}/{y}.png';
const OSM_ATTRIBUTION = '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors';

const mapReady = () => typeof L !== 'undefined';
const roundCoord = value => Math.round(value * 1e6) / 1e6;

function createMap(elementId, center = MAP_DEFAULT_CENTER, zoom = 13) {
  const element = document.getElementById(elementId);
  if (!element) return null;
  if (!mapReady()) {
    element.classList.add('map-offline');
    element.textContent = 'Không tải được bản đồ OpenStreetMap. Bạn vẫn có thể nhập tọa độ thủ công.';
    return null;
  }
  const map = L.map(element).setView(center, zoom);
  L.tileLayer(OSM_TILE_URL, { maxZoom: 19, attribution: OSM_ATTRIBUTION }).addTo(map);
  return map;
}

function mapPin(kind, label) {
  return L.divIcon({
    className: 'map-pin-wrap',
    html: `<span class="map-pin ${kind}">${label}</span>`,
    iconSize: [30, 30],
    iconAnchor: [15, 30],
    tooltipAnchor: [0, -28]
  });
}

function readPoint(form, latName, lngName) {
  const latInput = form.elements[latName];
  const lngInput = form.elements[lngName];
  if (latInput.value === '' || lngInput.value === '') return null;
  const lat = Number(latInput.value);
  const lng = Number(lngInput.value);
  const valid = Number.isFinite(lat) && Number.isFinite(lng) && Math.abs(lat) <= 90 && Math.abs(lng) <= 180;
  return valid ? [lat, lng] : null;
}

// Ghim kéo được, đồng bộ hai chiều với cặp ô vĩ độ/kinh độ trong form.
function bindPointField(map, form, { latName, lngName, kind, label, title, onChange }) {
  const write = latlng => {
    form.elements[latName].value = roundCoord(latlng.lat);
    form.elements[lngName].value = roundCoord(latlng.lng);
  };
  const marker = L.marker(readPoint(form, latName, lngName) || map.getCenter(), {
    icon: mapPin(kind, label), draggable: true, title
  }).addTo(map);
  if (title) marker.bindTooltip(title);
  const fromInputs = () => {
    const point = readPoint(form, latName, lngName);
    if (point) { marker.setLatLng(point); onChange?.(); }
  };
  form.elements[latName].addEventListener('input', fromInputs);
  form.elements[lngName].addEventListener('input', fromInputs);
  marker.on('dragend', () => { write(marker.getLatLng()); onChange?.(); });
  return {
    marker,
    set(latlng) { marker.setLatLng(latlng); write(latlng); onChange?.(); }
  };
}

// Lớp vẽ điểm đón (A), điểm đến (B) và đường nối cho một hoặc nhiều chuyến.
// Trả về danh sách điểm khi dữ liệu thay đổi, hoặc null nếu không có gì mới.
function createRouteLayer(map) {
  const layer = L.layerGroup().addTo(map);
  let lastKey = null;
  return trips => {
    const key = JSON.stringify(trips.map(trip => [trip.id, trip.pickupLatitude, trip.pickupLongitude,
      trip.destinationLatitude, trip.destinationLongitude]));
    if (key === lastKey) return null;
    lastKey = key;
    layer.clearLayers();
    const points = [];
    for (const trip of trips) {
      const pickup = [trip.pickupLatitude, trip.pickupLongitude];
      const destination = [trip.destinationLatitude, trip.destinationLongitude];
      L.polyline([pickup, destination], { color: '#00a950', weight: 4, opacity: .8, dashArray: '6 8' }).addTo(layer);
      L.marker(pickup, { icon: mapPin('pickup', 'A') }).bindTooltip('Điểm đón').addTo(layer);
      L.marker(destination, { icon: mapPin('destination', 'B') }).bindTooltip('Điểm đến').addTo(layer);
      points.push(pickup, destination);
    }
    return points;
  };
}

function fitPoints(map, points, maxZoom = 15) {
  if (!points.length) return;
  if (points.length === 1) { map.setView(points[0], maxZoom); return; }
  map.fitBounds(L.latLngBounds(points), { padding: [36, 36], maxZoom });
}
