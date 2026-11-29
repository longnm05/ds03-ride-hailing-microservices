const sessionKey = 'ds03-session';
const tripKey = 'ds03-current-trip';
let session = null;
try { session = JSON.parse(localStorage.getItem(sessionKey) || 'null'); } catch { localStorage.removeItem(sessionKey); }
const $ = id => document.getElementById(id);
const uuid = () => crypto.randomUUID();
const currentTripKey = () => `${tripKey}:${session.userId}`;
const money = amount => `${Number(amount || 0).toLocaleString('vi-VN')} đ`;
const shortTripId = id => `#${String(id || '').split('-')[0].toUpperCase()}`;
const tripStatus = {
  REQUESTED: 'Đang tìm tài xế',
  MATCHING: 'Đang ghép chuyến',
  DRIVER_ASSIGNED: 'Đã tìm thấy tài xế',
  DRIVER_ACCEPTED: 'Tài xế đã nhận chuyến',
  COMPLETED: 'Đã hoàn tất',
  CANCELLED: 'Đã hủy'
};
const eventNames = {
  PASSENGER: {
    'trip.payment.prepaid': 'Đã thanh toán trước thành công',
    'trip.requested': 'Đã gửi yêu cầu chuyến đi',
    'trip.driver.assigned': 'Đã tìm thấy tài xế',
    'trip.driver.accepted': 'Tài xế đã nhận chuyến',
    'trip.completed': 'Chuyến đi của bạn đã hoàn tất',
    'trip.cancelled': 'Chuyến đi của bạn đã bị hủy'
  },
  DRIVER: {
    'trip.driver.assigned': 'Bạn được phân công chuyến mới',
    'trip.driver.accepted': 'Bạn đã chấp nhận chuyến',
    'trip.completed': 'Bạn đã hoàn thành chuyến',
    'trip.cancelled': 'Chuyến được phân công đã bị hủy'
  }
};

async function api(path, options = {}) {
  const headers = {
    'Content-Type': 'application/json',
    ...(session?.accessToken && !path.startsWith('/identity/')
      ? { Authorization: `Bearer ${session.accessToken}` } : {}),
    ...(options.headers || {})
  };
  const response = await fetch(path, { ...options, headers });
  const raw = await response.text();
  let body;
  try { body = raw ? JSON.parse(raw) : {}; } catch { body = raw; }
  if (!response.ok) {
    if (response.status === 401 && !path.startsWith('/identity/')) {
      setSession(null);
      location.href = 'index.html';
    }
    const error = new Error(typeof body === 'string' ? body : (body.detail || body.message || `HTTP ${response.status}`));
    error.status = response.status;
    throw error;
  }
  return body;
}

function setSession(value) {
  session = value;
  if (value) localStorage.setItem(sessionKey, JSON.stringify(value));
  else localStorage.removeItem(sessionKey);
}

function header() {
  const page = document.body.dataset.page;
  if (page === 'auth') {
    if (session) location.href = session.role === 'DRIVER' ? 'driver.html' : 'passenger.html';
    return !session;
  }
  if (!session) { location.href = 'index.html'; return false; }
  if (page === 'passenger' && session.role !== 'PASSENGER') { location.href = 'driver.html'; return false; }
  if (page === 'driver' && session.role !== 'DRIVER') { location.href = 'passenger.html'; return false; }
  $('sessionText').textContent = `${session.fullName || session.email} · ${session.role}`;
  document.querySelectorAll('nav a').forEach(link => {
    link.hidden = (session.role === 'PASSENGER' && link.getAttribute('href') === 'driver.html')
      || (session.role === 'DRIVER' && link.getAttribute('href') === 'passenger.html');
  });
  $('logoutButton').onclick = () => { setSession(null); location.href = 'index.html'; };
  return true;
}

function auth() {
  document.querySelectorAll('.tab').forEach(tab => {
    tab.onclick = () => {
      document.querySelectorAll('.tab').forEach(other => other.classList.toggle('active', other === tab));
      $('loginForm').classList.toggle('hidden', tab.dataset.tab !== 'login');
      $('registerForm').classList.toggle('hidden', tab.dataset.tab !== 'register');
      $('authMessage').textContent = '';
      registerMap?.invalidateSize();
    };
  });
  const role = $('registerRole');
  let registerMap = null;
  const showRegisterMap = () => {
    if (registerMap) { registerMap.invalidateSize(); return; }
    registerMap = createMap('registerMap');
    if (!registerMap) return;
    const form = $('registerForm');
    const field = bindPointField(registerMap, form, {
      latName: 'latitude', lngName: 'longitude', kind: 'driver', label: 'Xe', title: 'Vị trí xe'
    });
    registerMap.setView(field.marker.getLatLng(), 14);
    registerMap.on('click', event => field.set(event.latlng));
  };
  const toggleDriverFields = () => {
    const isDriver = role.value === 'DRIVER';
    $('driverRegistrationFields').classList.toggle('hidden', !isDriver);
    $('driverRegistrationFields').querySelector('[name=vehiclePlate]').required = isDriver;
    if (isDriver) showRegisterMap();
  };
  role.onchange = toggleDriverFields;
  toggleDriverFields();

  $('loginForm').onsubmit = async event => {
    event.preventDefault();
    $('authMessage').textContent = 'Đang đăng nhập…';
    try {
      const data = Object.fromEntries(new FormData(event.currentTarget));
      setSession(await api('/identity/api/v1/auth/login', { method: 'POST', body: JSON.stringify(data) }));
      location.href = session.role === 'DRIVER' ? 'driver.html' : 'passenger.html';
    } catch (error) { $('authMessage').textContent = `Đăng nhập thất bại: ${error.message}`; }
  };

  $('registerForm').onsubmit = async event => {
    event.preventDefault();
    $('authMessage').textContent = 'Đang tạo tài khoản…';
    const data = Object.fromEntries(new FormData(event.currentTarget));
    const driverProfile = data.role === 'DRIVER' ? {
      displayName: data.fullName,
      vehiclePlate: data.vehiclePlate,
      latitude: Number(data.latitude),
      longitude: Number(data.longitude)
    } : null;
    delete data.vehiclePlate;
    delete data.latitude;
    delete data.longitude;
    try {
      const account = await api('/identity/api/v1/auth/register', {
        method: 'POST', headers: { 'X-Correlation-Id': uuid() }, body: JSON.stringify(data)
      });
      setSession(account);
      if (driverProfile) {
        await api('/driver/api/v1/drivers', {
          method: 'POST', headers: { 'X-Correlation-Id': uuid() },
          body: JSON.stringify({ userId: account.userId, ...driverProfile })
        });
      }
      location.href = account.role === 'DRIVER' ? 'driver.html' : 'passenger.html';
    } catch (error) { $('authMessage').textContent = `Đăng ký thất bại: ${error.message}`; }
  };
}

function drawTrip(trip) {
  $('tripEmpty').classList.add('hidden');
  $('tripDetails').classList.remove('hidden');
  $('tripStatusBadge').textContent = tripStatus[trip.status] || trip.status;
  $('tripIdShort').textContent = `Mã chuyến: ${shortTripId(trip.id)}`;
  $('pickupSummary').textContent = `${trip.pickupLatitude}, ${trip.pickupLongitude}`;
  $('destinationSummary').textContent = `${trip.destinationLatitude}, ${trip.destinationLongitude}`;
  showTripRoute(trip);
  let summary = `Giá cước: ${money(trip.fare)}. `;
  summary += trip.paymentMethod === 'PAY_NOW' ? 'Đã chọn thanh toán trước. ' : 'Thanh toán sau chuyến đi. ';
  if (trip.status === 'REQUESTED' || trip.status === 'MATCHING') summary += 'Đang tìm tài xế.';
  else if (trip.status === 'COMPLETED') summary += 'Chuyến đã hoàn tất và thanh toán thành công.';
  else if (trip.status === 'CANCELLED') {
    summary += ({ NO_DRIVER: 'Chưa có tài xế sẵn sàng. Bạn có thể đặt chuyến mới.',
      PAYMENT_FAILED: 'Thanh toán giả lập thất bại, chuyến đã hủy.',
      DRIVER_REJECTED: 'Tài xế từ chối, chuyến đã hủy. Bạn có thể đặt chuyến mới.'
    }[trip.cancellationReason] || 'Chuyến đã hủy.');
  }
  else {
    summary += 'Đang tải thông tin tài xế…';
    loadPassengerDriver(trip, summary);
  }
  $('driverSummary').textContent = summary;
  refreshTripNotifications(trip.id, $('tripNotifications'));
}

let tripRouteView = null;
function showTripRoute(trip) {
  if (!tripRouteView) {
    const map = createMap('tripMap');
    if (!map) return;
    tripRouteView = { map, draw: createRouteLayer(map) };
  }
  // Khung bản đồ vừa được hiện ra nên Leaflet cần đo lại kích thước.
  tripRouteView.map.invalidateSize();
  const points = tripRouteView.draw([trip]);
  if (points) fitPoints(tripRouteView.map, points);
}

function bookingMap() {
  const map = createMap('bookingMap');
  if (!map) return;
  const form = $('tripForm');
  const route = L.polyline([], { color: '#00a950', weight: 4, opacity: .8, dashArray: '6 8' }).addTo(map);
  const fields = {};
  const redraw = () => route.setLatLngs([fields.pickup.marker.getLatLng(), fields.destination.marker.getLatLng()]);
  fields.pickup = bindPointField(map, form, {
    latName: 'pickupLatitude', lngName: 'pickupLongitude', kind: 'pickup', label: 'A', title: 'Điểm đón', onChange: redraw
  });
  fields.destination = bindPointField(map, form, {
    latName: 'destinationLatitude', lngName: 'destinationLongitude', kind: 'destination', label: 'B', title: 'Điểm đến', onChange: redraw
  });
  redraw();
  fitPoints(map, [fields.pickup.marker.getLatLng(), fields.destination.marker.getLatLng()]);

  let target = 'pickup';
  const buttons = form.querySelectorAll('[data-map-target]');
  const selectTarget = value => {
    target = value;
    buttons.forEach(button => button.classList.toggle('active', button.dataset.mapTarget === value));
  };
  buttons.forEach(button => { button.onclick = () => selectTarget(button.dataset.mapTarget); });
  map.on('click', event => {
    fields[target].set(event.latlng);
    // Chọn xong điểm đón thì chuyển sang chọn điểm đến cho nhanh.
    if (target === 'pickup') selectTarget('destination');
  });
}

async function loadPassengerDriver(trip, prefix) {
  try {
    const driver = await api(`/driver/api/v1/drivers/${trip.driverId}/public`);
    const driverLabel = driver.displayName.startsWith('Tài xế ')
      ? driver.displayName : `Tài xế: ${driver.displayName}`;
    $('driverSummary').textContent = `${prefix.replace('Đang tải thông tin tài xế…', '')}${driverLabel} · Biển số ${driver.vehiclePlate}.`;
  } catch {
    $('driverSummary').textContent = `${prefix.replace('Đang tải thông tin tài xế…', '')}Tài xế đã được phân công.`;
  }
}

async function refreshTripNotifications(tripId, holder) {
  if (!holder) return;
  try {
    const events = await api(`/notification/api/v1/notifications/trip/${tripId}`);
    const names = eventNames[session.role] || {};
    const visibleEvents = events.filter(event => names[event.eventType]);
    holder.innerHTML = visibleEvents.length ? visibleEvents.slice(0, 5).map(event =>
      `<div class="notification"><b>${names[event.eventType]}</b><small>${new Date(event.createdAt).toLocaleString('vi-VN')}</small></div>`
    ).join('') : 'Chưa có thông báo mới.';
  } catch (error) { holder.textContent = `Không tải được thông báo: ${error.message}`; }
}

async function refreshTrip(quiet = false) {
  const saved = JSON.parse(localStorage.getItem(currentTripKey()) || 'null');
  if (!saved || ['COMPLETED', 'CANCELLED'].includes(saved.status)) return;
  try {
    const trip = await api(`/trip/api/v1/trips/${saved.id}`);
    localStorage.setItem(currentTripKey(), JSON.stringify(trip));
    drawTrip(trip);
  } catch (error) {
    if (!quiet) $('driverSummary').textContent = `Không cập nhật được chuyến: ${error.message}`;
  }
}

function passenger() {
  $('passengerId').value = session.userId;
  bookingMap();
  const saved = JSON.parse(localStorage.getItem(currentTripKey()) || 'null');
  if (saved?.passengerId === session.userId) { drawTrip(saved); refreshTrip(true); }
  $('tripForm').onsubmit = async event => {
    event.preventDefault();
    const data = Object.fromEntries(new FormData(event.currentTarget));
    for (const key of ['pickupLatitude', 'pickupLongitude', 'destinationLatitude', 'destinationLongitude']) {
      data[key] = Number(data[key]);
    }
    delete data.pickupLabel;
    delete data.destinationLabel;
    try {
      const trip = await api('/trip/api/v1/trips', {
        method: 'POST',
        headers: { 'Idempotency-Key': uuid(), 'X-Correlation-Id': uuid() },
        body: JSON.stringify(data)
      });
      localStorage.setItem(currentTripKey(), JSON.stringify(trip));
      drawTrip(trip);
    } catch (error) { alert(`Tạo chuyến thất bại: ${error.message}`); }
  };
  setInterval(() => refreshTrip(true), 3000);
}

function show(message) { $('resultPanel').textContent = message; }

let driverMapView = null;
function driverMap() {
  const map = createMap('driverMap');
  if (!map) return;
  const marker = L.marker(MAP_DEFAULT_CENTER, { icon: mapPin('driver', 'Xe'), draggable: true, title: 'Vị trí của bạn' })
    .bindTooltip('Vị trí của bạn');
  driverMapView = { map, marker, draw: createRouteLayer(map), placed: false, saving: false, savedAt: 0 };
  marker.on('dragstart', () => { driverMapView.saving = true; });
  marker.on('dragend', () => saveDriverLocation(marker.getLatLng()));
  map.on('click', event => {
    if (!driverMapView.placed) return;
    marker.setLatLng(event.latlng);
    saveDriverLocation(event.latlng);
  });
}

async function saveDriverLocation(latlng) {
  const view = driverMapView;
  const driverId = $('driverId').value;
  if (!driverId) { view.saving = false; return; }
  view.saving = true;
  try {
    const profile = await api(`/driver/api/v1/drivers/${driverId}/location`, {
      method: 'PUT', headers: { 'X-Correlation-Id': uuid() },
      body: JSON.stringify({ latitude: roundCoord(latlng.lat), longitude: roundCoord(latlng.lng) })
    });
    view.marker.setLatLng([profile.latitude, profile.longitude]);
    show(`Đã cập nhật vị trí: ${profile.latitude}, ${profile.longitude}.`);
  } catch (error) { show(`Không cập nhật được vị trí: ${error.message}`); }
  finally { view.saving = false; view.savedAt = Date.now(); }
}

// Không ghi đè ghim khi tài xế đang kéo/lưu, hoặc khi dữ liệu poll được gửi trước lần lưu cuối.
function updateDriverMarker(profile, requestedAt) {
  const view = driverMapView;
  if (!view || view.saving || requestedAt < view.savedAt) return;
  const point = [profile.latitude, profile.longitude];
  view.marker.setLatLng(point);
  if (!view.placed) {
    view.marker.addTo(view.map);
    view.map.setView(point, 14);
    view.placed = true;
  }
}

function showDriverTrips(trips) {
  const view = driverMapView;
  if (!view) return;
  const points = view.draw(trips);
  if (points?.length) fitPoints(view.map, [...points, view.marker.getLatLng()]);
}

async function loadDriverTrips() {
  const driverId = $('driverId').value;
  const holder = $('assignedTrips');
  if (!driverId) { holder.textContent = 'Tạo hồ sơ tài xế để bắt đầu nhận chuyến.'; return; }
  try {
    const trips = await api(`/trip/api/v1/trips/driver/${driverId}/active`);
    showDriverTrips(trips);
    holder.className = 'notification-list';
    holder.innerHTML = trips.length ? trips.map(trip => `
      <div class="notification">
        <b>${trip.status === 'DRIVER_ASSIGNED' ? 'Có chuyến mới' : 'Đang thực hiện chuyến'}</b>
        <small>Đón: ${trip.pickupLatitude}, ${trip.pickupLongitude} · Đến: ${trip.destinationLatitude}, ${trip.destinationLongitude}</small>
        <small>Giá cước: ${money(trip.fare)}</small>
        <div class="trip-buttons">${trip.status === 'DRIVER_ASSIGNED'
          ? `<button data-trip="${trip.id}" data-driver-action="accept">Chấp nhận</button>
             <button class="outline-button" data-trip="${trip.id}" data-driver-action="reject">Từ chối</button>`
          : `<button data-trip="${trip.id}" data-driver-action="complete">${trip.paymentMethod === 'PAY_NOW' ? 'Hoàn tất chuyến' : 'Hoàn tất & thanh toán trả sau'}</button>`}
        </div>
      </div>`).join('') : 'Chưa có chuyến nào được phân công.';
    holder.querySelectorAll('[data-driver-action]').forEach(button => {
      button.onclick = () => driverAction(button.dataset.driverAction, button.dataset.trip);
    });
    const notificationHolder = $('driverNotifications');
    if (trips.length) refreshTripNotifications(trips[0].id, notificationHolder);
    else notificationHolder.textContent = 'Chưa có chuyến đang hoạt động.';
  } catch (error) { holder.textContent = `Không tải được chuyến: ${error.message}`; }
}

async function driverAction(action, tripId) {
  try {
    const trip = await api(`/trip/api/v1/trips/${tripId}/${action}`, {
      method: 'POST', headers: { 'X-Correlation-Id': uuid() }
    });
    show(`Chuyến ${shortTripId(trip.id)}: ${tripStatus[trip.status] || trip.status}.`);
    await loadDriverTrips();
    if (action !== 'accept') await loadDriverProfile();
  } catch (error) { show(`Không xử lý được chuyến: ${error.message}`); }
}

async function loadDriverProfile() {
  try {
    const requestedAt = Date.now();
    const profile = await api(`/driver/api/v1/drivers/user/${session.userId}`);
    $('driverId').value = profile.id;
    updateDriverMarker(profile, requestedAt);
    $('driverDisplayName').textContent = `Tài xế: ${profile.displayName}`;
    $('driverStatusText').textContent = `${profile.displayName} · Biển số ${profile.vehiclePlate} · ${profile.status}`;
    $('driverForm').classList.remove('hidden');
    const busy = profile.status === 'BUSY';
    $('driverForm').querySelectorAll('input[type=radio],button').forEach(control => { control.disabled = busy; });
    if (!busy) $('driverForm').querySelector(`[value=${profile.status}]`).checked = true;
    await loadDriverTrips();
  } catch (error) {
    if (error.status !== 404) {
      $('driverStatusText').textContent = `Không tải được hồ sơ: ${error.message}`;
      return;
    }
    $('driverForm').classList.add('hidden');
    $('driverStatusText').textContent = 'Tài khoản chưa có hồ sơ tài xế. Hãy đăng xuất và đăng ký lại.';
  }
}

function driver() {
  driverMap();
  loadDriverProfile();
  $('driverForm').onsubmit = async event => {
    event.preventDefault();
    const data = Object.fromEntries(new FormData(event.currentTarget));
    try {
      const profile = await api(`/driver/api/v1/drivers/${data.driverId}/status`, {
        method: 'PUT', headers: { 'X-Correlation-Id': uuid() },
        body: JSON.stringify({ status: data.status })
      });
      show(`Trạng thái của ${profile.displayName}: ${profile.status}.`);
      await loadDriverProfile();
    } catch (error) { show(`Không cập nhật được trạng thái: ${error.message}`); }
  };
  setInterval(loadDriverProfile, 3000);
}

async function health() {
  const grid = $('healthGrid');
  grid.innerHTML = '';
  await Promise.all([
    ['identity', '/identity/actuator/health'],
    ['driver', '/driver/actuator/health'],
    ['trip', '/trip/actuator/health'],
    ['matching', '/matching/actuator/health'],
    ['payment', '/payment/actuator/health'],
    ['notification', '/notification/actuator/health']
  ].map(async ([name, path]) => {
    const card = document.createElement('div');
    card.className = 'health';
    card.innerHTML = `<span>${name}-service</span><strong>Đang kiểm tra…</strong>`;
    grid.append(card);
    try { card.querySelector('strong').textContent = (await api(path)).status || 'UP'; }
    catch { card.classList.add('down'); card.querySelector('strong').textContent = 'DOWN'; }
  }));
}

async function notices() {
  const holder = $('notifications');
  try {
    const events = await api('/notification/api/v1/notifications');
    holder.innerHTML = events.length ? events.slice(0, 20).map(event =>
      `<div class="notification"><b>${event.eventType}</b><small>${event.correlationId || 'Không có correlation ID'} · ${new Date(event.createdAt).toLocaleString('vi-VN')}</small></div>`
    ).join('') : 'Chưa có thông báo.';
  } catch (error) { holder.textContent = `Không tải được thông báo: ${error.message}`; }
}

function dashboard() {
  health(); notices();
  $('refreshHealth').onclick = health;
  $('refreshNotifications').onclick = notices;
}

if (header()) ({ auth, passenger, driver, dashboard }[document.body.dataset.page]?.());
