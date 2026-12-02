const API = "";
const tokenKey = "rutalibre_token";
const userKey = "rutalibre_user";
const refreshKey = "rutalibre_refresh";
let refreshInFlight = null;
let session = JSON.parse(localStorage.getItem(userKey) || "null");
let routeDraft = { routeId: null, waypoints: [] };
let currentRouteId = null;

const main = document.querySelector("#mainContent");
const loginDialog = document.querySelector("#loginDialog");

function storeSession(result) {
  localStorage.setItem(tokenKey, result.token);
  localStorage.setItem(refreshKey, result.refreshToken);
  session = { id: result.id, name: result.name };
  localStorage.setItem(userKey, JSON.stringify(session));
}

async function renewSession(failedToken) {
  if (!refreshInFlight) {
    const renew = async () => {
      if (localStorage.getItem(tokenKey) !== failedToken) return Boolean(localStorage.getItem(tokenKey));
      const refreshToken = localStorage.getItem(refreshKey);
      if (!refreshToken) return false;
      const response = await fetch(API + "/auth/refresh", {
        method: "POST", headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ refreshToken })
      });
      if (response.status === 401) return false;
      if (!response.ok) throw new Error("No se pudo renovar la sesión. Inténtalo de nuevo");
      const result = await response.json();
      // No restaurar la sesión si se cerró mientras esperábamos la respuesta.
      if (localStorage.getItem(refreshKey) !== refreshToken) {
        await fetch(API + "/auth/logout", {
          method: "POST", headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ refreshToken: result.refreshToken })
        });
        return false;
      }
      storeSession(result);
      return true;
    };
    // Coordinar también pestañas distintas cuando el navegador ofrece Web Locks.
    const pending = navigator.locks ? navigator.locks.request("rutalibre-refresh", renew) : renew();
    refreshInFlight = pending.finally(() => { refreshInFlight = null; });
  }
  return refreshInFlight;
}

async function api(path, options = {}, retried = false) {
  const headers = { ...(options.headers || {}) };
  if (options.body && !(options.body instanceof FormData)) headers["Content-Type"] = "application/json";
  const token = localStorage.getItem(tokenKey);
  if (token) headers.Authorization = `Bearer ${token}`;
  const response = await fetch(API + path, { ...options, headers });
  if (response.status === 401) {
    if (!retried && !path.startsWith("/auth/")) {
      // Otra petición puede haber renovado mientras esta esperaba su respuesta.
      if (localStorage.getItem(tokenKey) !== token || await renewSession(token)) {
        return api(path, options, true);
      }
    }
    if (!path.startsWith("/auth/")) logout(false);
    throw new Error(path === "/auth/login" ? "Correo o contraseña incorrectos" : "Inicia sesión para continuar");
  }
  if (!response.ok) {
    let message = `Error ${response.status}`;
    try { const body = await response.json(); message = body.detail || body.title || message; } catch (_) { }
    throw new Error(message);
  }
  if (response.status === 204) return null;
  return response.json();
}

function pageHeader(title, actionText = "") {
  return `<header class="feed-header"><h1>${title}</h1>${actionText ? `<button data-action="${actionText}">${actionText}</button>` : ""}</header>`;
}

function escapeHtml(value = "") {
  return String(value).replace(/[&<>'"]/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", "'": "&#39;", '"': "&quot;" }[c]));
}

function toast(message) {
  const element = document.createElement("div");
  element.className = "toast"; element.textContent = message;
  document.querySelector("#toastRegion").append(element);
  setTimeout(() => element.remove(), 4200);
}

function isAuthenticated() { return Boolean(localStorage.getItem(tokenKey)); }

function requireAuth() {
  if (isAuthenticated()) return true;
  loginDialog.showModal();
  return false;
}

function logout(show = true) {
  const refreshToken = localStorage.getItem(refreshKey);
  localStorage.removeItem(tokenKey); localStorage.removeItem(userKey);
  localStorage.removeItem(refreshKey); session = null;
  if (refreshToken) {
    fetch(API + "/auth/logout", {
      method: "POST", headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ refreshToken })
    }).catch(() => { if (show) toast("Sesión cerrada en este navegador; no se pudo revocar en el servidor"); });
  }
  updateUser();
  if (show) toast("Sesión cerrada");
  location.hash = "#inicio";
}

function updateUser() {
  const name = session?.name || "Invitado";
  const handle = session?.id ? `@${session.id}` : "Inicia sesión";
  document.querySelector("#sidebarName").textContent = name;
  document.querySelector("#sidebarHandle").textContent = handle;
  document.querySelector("#sidebarAvatar").textContent = name.charAt(0).toUpperCase();
}

async function renderPage() {
  let page = location.hash.replace("#", "") || "inicio";
  document.querySelectorAll("[data-route]").forEach(link => link.classList.toggle("active", link.dataset.route === page));
  main.focus({ preventScroll: true });
  try {
    if (page === "crear") await renderCreate();
    else if (page === "perfil") await renderProfile();
    else if (page === "explorar") await renderExplore();
    else await renderHome();
  } catch (error) { main.innerHTML = pageHeader("Error") + `<div class="empty-state"><div class="empty-icon">⚠</div><p>${escapeHtml(error.message)}</p></div>`; }
}

async function renderHome() {
  main.innerHTML = pageHeader("Inicio", "Publicar") + `<section class="composer" id="quickComposer"><textarea maxlength="500" placeholder="¿Qué ruta recorres hoy?"></textarea><div class="composer-actions"><button class="secondary" data-go="crear">＋ Ruta</button><button class="primary" id="quickPost">Publicar</button></div></section><div id="homeFeed"><div class="empty-state">Cargando publicaciones…</div></div>`;
  if (!isAuthenticated()) document.querySelector("#quickComposer").style.display = "none";
  loadFeed();
}

async function loadFeed() {
  const feed = document.querySelector("#homeFeed");
  if (!feed) return;
  try {
    const data = await api("/publications?page=0&size=20&sort=createdAt,desc");
    const items = data.content || [];
    if (!items.length) {
      feed.innerHTML = `<div class="empty-state"><div class="empty-icon">🏍️</div><h2>El viaje empieza aquí</h2><p>Crea una publicación o una ruta para comenzar la comunidad.</p></div>`;
      return;
    }
    feed.innerHTML = items.map(publicationCard).join("");
  } catch (error) {
    feed.innerHTML = `<div class="empty-state"><p>${escapeHtml(error.message)}</p></div>`;
  }
}

function publicationCard(post) {
  const photo = post.photo?.length ? `<img alt="" src="data:image/jpeg;base64,${post.photo}" style="width:100%;border-radius:14px;margin-top:10px">` : "";
  return `<article class="feed-card" data-post="${post.id}">
    <div class="post-head"><span class="avatar">${escapeHtml((post.authorUsername || "?").charAt(0).toUpperCase())}</span><div class="post-meta"><b>@${escapeHtml(post.authorUsername)}</b><span>· ${formatDate(post.createdAt)}</span></div></div>
    <div class="post-content"><h2>${escapeHtml(post.title)}</h2><p>${escapeHtml(post.content)}</p>${post.routeId ? `<button class="secondary" data-open-route="${post.routeId}">Ver ruta #${post.routeId}</button>` : ""}${photo}</div>
    <div class="post-actions"><button data-comment="${post.id}">◯ Comentar</button><button data-share="${post.id}">↗ Compartir</button></div>
  </article>`;
}

async function renderExplore() {
  main.innerHTML = pageHeader("Explorar") + `<div id="exploreResults"><div class="empty-state">Cargando rutas…</div></div>`;
  try {
    const data = await api("/routes?page=0&size=20&sort=createdAt,desc");
    const routes = data.content || [];
    const root = document.querySelector("#exploreResults");
    if (!routes.length) root.innerHTML = `<div class="empty-state"><div class="empty-icon">🗺️</div><h2>No hay rutas todavía</h2><p>Crea la primera ruta de la comunidad.</p></div>`;
    else root.innerHTML = routes.map(routeCard).join("");
  } catch (error) { document.querySelector("#exploreResults").innerHTML = `<div class="empty-state"><p>${escapeHtml(error.message)}</p></div>`; }
}

function routeCard(route) {
  return `<article class="feed-card"><div class="post-head"><span class="avatar">@</span><div class="post-meta"><b>${escapeHtml(route.name)}</b><span>· @${escapeHtml(route.ownerUsername)}</span></div></div><div class="post-content"><p>${escapeHtml(route.description || "Ruta sin descripción")}</p><p>${route.distanceKm ? `${route.distanceKm.toFixed(1)} km` : "Sin calcular"} · ${route.durationSeconds ? formatDuration(route.durationSeconds) : "Pendiente"}</p><button class="secondary" data-open-route="${route.id}">Abrir ruta</button></div></article>`;
}

async function renderProfile() {
  if (!requireAuth()) { main.innerHTML = pageHeader("Perfil") + `<div class="empty-state"><div class="empty-icon">◉</div><h2>Accede a tu perfil</h2><button class="primary" id="openLogin">Iniciar sesión</button></div>`; return; }
  main.innerHTML = pageHeader("Perfil") + `<section class="profile-hero"><div class="profile-cover"></div><div class="profile-info"><span class="avatar">${escapeHtml((session?.name || session?.id || "U").charAt(0).toUpperCase())}</span><div class="profile-name"><h2>${escapeHtml(session?.name || session?.id || "Usuario")}</h2><p>@${escapeHtml(session?.id || "usuario")}</p></div><div class="profile-actions"><button class="secondary" id="editProfile">Editar perfil</button></div></div></section><div class="profile-tabs"><button class="active" data-profile-tab="routes">Rutas</button><button data-profile-tab="posts">Publicaciones</button><button data-profile-tab="garage">Moto</button></div><div id="profileContent"><div class="empty-state">Cargando…</div></div>`;
  loadProfileRoutes();
}

async function loadProfileRoutes() {
  const root = document.querySelector("#profileContent");
  try {
    const [routes, publications, bikes] = await Promise.all([
      api("/routes?page=0&size=50&sort=createdAt,desc"),
      api("/publications?page=0&size=50&sort=createdAt,desc"),
      api("/motorbikes?page=0&size=50&sort=id,desc")
    ]);
    window.profileRoutes = (routes.content || []).filter(r => r.ownerUsername === session?.id);
    window.profilePosts = (publications.content || []).filter(p => p.authorUsername === session?.id);
    window.profileBikes = (bikes.content || []).filter(b => b.ownerUsername === session?.id);
    showProfileTab("routes");
  } catch (error) { root.innerHTML = `<div class="empty-state"><p>${escapeHtml(error.message)}</p></div>`; }
}

function showProfileTab(tab) {
  document.querySelectorAll("[data-profile-tab]").forEach(b => b.classList.toggle("active", b.dataset.profileTab === tab));
  const root = document.querySelector("#profileContent");
  if (tab === "routes") root.innerHTML = window.profileRoutes?.length ? window.profileRoutes.map(routeCard).join("") : `<div class="empty-state"><p>Aún no has creado rutas.</p><button class="primary" data-go="crear">Crear ruta</button></div>`;
  if (tab === "posts") root.innerHTML = window.profilePosts?.length ? window.profilePosts.map(publicationCard).join("") : `<div class="empty-state"><p>Aún no has publicado nada.</p></div>`;
  if (tab === "garage") root.innerHTML = window.profileBikes?.length ? window.profileBikes.map(b => `<article class="feed-card"><h2>🏍️ ${escapeHtml(b.brand)} ${escapeHtml(b.model)}</h2><p>${b.year}</p></article>`).join("") : `<div class="empty-state"><p>No tienes motos en el garaje.</p><button class="primary" id="addBike">Añadir moto</button></div>`;
}

async function renderCreate() {
  if (!requireAuth()) { main.innerHTML = pageHeader("Crear ruta") + `<div class="empty-state"><div class="empty-icon">＋</div><h2>Inicia sesión para crear una ruta</h2></div>`; return; }
  main.innerHTML = `${pageHeader("Crear ruta")}<section class="route-form"><div class="route-form-grid"><label>Nombre de la ruta<input id="routeName" placeholder="Costa da Morte"></label><label>Privacidad<select id="routePrivate"><option value="false">Pública</option><option value="true">Privada</option></select></label><label class="span-two">Descripción<textarea id="routeDescription" placeholder="Cuenta qué hace especial a esta ruta"></textarea></label></div><div id="routeMap" class="map-editor"></div><div class="waypoint-list" id="waypointList"><div class="empty-state">Haz clic en el mapa para añadir puntos.</div></div><div style="display:flex;justify-content:flex-end;gap:8px;margin-top:12px"><button class="secondary" id="clearDraft">Limpiar</button><button class="primary" id="createRoute">Crear y calcular ruta</button></div></section>`;
  routeDraft = { routeId: null, waypoints: [] };
  initDraftMap();
}

function initDraftMap() {
  if (!window.L) return;
  const map = L.map("routeMap").setView([42.75, -8.0], 7);
  L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", { attribution: "&copy; OpenStreetMap contributors", maxZoom: 19 }).addTo(map);
  window.draftMap = map; window.draftMarkers = [];
  map.on("click", event => {
    routeDraft.waypoints.push({ lat: event.latlng.lat, lng: event.latlng.lng });
    const marker = L.marker(event.latlng).addTo(map).bindPopup(`Punto ${routeDraft.waypoints.length}`).openPopup();
    window.draftMarkers.push(marker);
    renderWaypoints();
  });
  setTimeout(() => map.invalidateSize(), 100);
}

function renderWaypoints() {
  const list = document.querySelector("#waypointList");
  if (!routeDraft.waypoints.length) { list.innerHTML = `<div class="empty-state">Haz clic en el mapa para añadir puntos.</div>`; return; }
  list.innerHTML = routeDraft.waypoints.map((p, i) => `<div class="waypoint-row"><span>${i + 1}</span><div><b>Punto ${i + 1}</b><small>${p.lat.toFixed(5)}, ${p.lng.toFixed(5)}</small></div><button class="danger" data-remove-point="${i}">Eliminar</button></div>`).join("");
}

async function createRouteDraft() {
  const name = document.querySelector("#routeName")?.value.trim();
  const description = document.querySelector("#routeDescription")?.value.trim();
  const privateRoute = document.querySelector("#routePrivate")?.value === "true";
  if (!name) return toast("Escribe un nombre para la ruta");
  if (routeDraft.waypoints.length < 2) return toast("Añade al menos dos puntos en el mapa");
  try {
    const route = await api("/routes", { method: "POST", body: JSON.stringify({ name, description, privateRoute, useHighways: 0.5, useTolls: 0.5, useTrails: 0 }) });
    routeDraft.routeId = route.id;
    for (let i = 0; i < routeDraft.waypoints.length; i++) {
      const p = routeDraft.waypoints[i];
      const place = await api("/places", { method: "POST", body: JSON.stringify({ latitude: p.lat, longitude: p.lng, type: "PASS_THROUGH", name: `Punto ${i + 1}`, description: null }) });
      await api(`/routes/${route.id}/waypoints`, { method: "POST", body: JSON.stringify({ placeId: place.id, position: i }) });
    }
    const calculated = await api(`/routes/${route.id}/calculate`, { method: "POST" });
    toast(`Ruta creada${calculated.distanceKm ? `: ${calculated.distanceKm.toFixed(1)} km` : ""}`);
    await openRoute(route.id);
  } catch (error) { toast(error.message); }
}

async function openRoute(id) {
  currentRouteId = id;
  try {
    const detail = await api(`/routes/${id}/detail`);
    main.innerHTML = `${pageHeader(detail.route.name)}<div class="route-form"><p>${escapeHtml(detail.route.description || "Sin descripción")}</p><p>${detail.route.distanceKm ? `${detail.route.distanceKm.toFixed(1)} km · ${formatDuration(detail.route.durationSeconds)}` : "Ruta todavía sin calcular"}</p><div id="detailMap" class="map-editor"></div><div class="waypoint-list">${detail.waypoints.map((w, i) => `<div class="waypoint-row"><span>${i + 1}</span><div><b>${escapeHtml(w.name || `Punto ${i + 1}`)}</b><small>${w.latitude.toFixed(5)}, ${w.longitude.toFixed(5)}</small></div></div>`).join("")}</div><div style="display:flex;gap:8px"><button class="primary" id="recalculateRoute">Calcular de nuevo</button><button class="secondary" data-go="crear">Nueva ruta</button></div></div>`;
    const map = L.map("detailMap").setView([detail.waypoints[0]?.latitude || 42.75, detail.waypoints[0]?.longitude || -8], 7);
    L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", { attribution: "&copy; OpenStreetMap contributors", maxZoom: 19 }).addTo(map);
    const markers = detail.waypoints.map((w, i) => L.marker([w.latitude, w.longitude]).bindPopup(`${i + 1}. ${w.name || "Punto"}`).addTo(map));
    if (detail.waypoints.length) map.fitBounds(markers.map(m => m.getLatLng()), { padding: [30, 30] });
    if (detail.route.calculated) {
      const geometry = await api(`/routes/${id}/geometry`).catch(() => null);
      if (geometry?.coordinates?.length) {
        const line = L.geoJSON({ type: "LineString", coordinates: geometry.coordinates }, { coordsToLatLng: c => L.latLng(c[1], c[0]), style: { color: "#ff6b35", weight: 5 } }).addTo(map);
        map.fitBounds(line.getBounds(), { padding: [30, 30] });
      }
    }
  } catch (error) { toast(error.message); }
}

async function createPublication() {
  if (!requireAuth()) return;
  const text = document.querySelector("#quickComposer textarea")?.value.trim();
  if (!text) return toast("Escribe el contenido de la publicación");
  try {
    await api("/publications", { method: "POST", body: JSON.stringify({ routeId: null, title: "Nueva publicación", content: text, photo: null }) });
    document.querySelector("#quickComposer textarea").value = "";
    toast("Publicación creada"); loadFeed();
  } catch (error) { toast(error.message); }
}

async function openComments(postId) {
  try {
    const data = await api(`/publications/${postId}/comments?page=0&size=20&sort=createdAt,desc`);
    const text = prompt("Escribe tu comentario");
    if (!text) return;
    await api("/comments", { method: "POST", body: JSON.stringify({ publicationId: postId, content: text }) });
    toast("Comentario publicado");
  } catch (error) { toast(error.message); }
}

async function addMotorbike() {
  const brand = prompt("Marca"); if (!brand) return;
  const model = prompt("Modelo"); if (!model) return;
  const year = Number(prompt("Año"));
  if (!year) return;
  try { await api("/motorbikes", { method: "POST", body: JSON.stringify({ brand, model, year }) }); toast("Moto añadida"); loadProfileRoutes(); }
  catch (error) { toast(error.message); }
}

function formatDate(value) { return value ? new Date(value).toLocaleDateString("es-ES", { day: "numeric", month: "short" }) : ""; }
function formatDuration(seconds) { if (!seconds) return ""; const h = Math.floor(seconds / 3600), m = Math.round((seconds % 3600) / 60); return h ? `${h} h ${m} min` : `${m} min`; }

async function refreshSidebarData() {
  if (!isAuthenticated()) {
    document.querySelector("#nearRoutes").innerHTML = `<a class="compact-item" href="#explorar"><span class="avatar">⌕</span><div>Explorar rutas<small>Descubre nuevos viajes</small></div></a>`;
    document.querySelector("#garageSummary").innerHTML = `<a class="compact-item" href="#perfil"><span class="avatar">◉</span><div>Tu perfil<small>Inicia sesión</small></div></a>`;
    return;
  }
  try {
    const [routes, bikes] = await Promise.all([api("/routes?page=0&size=5&sort=createdAt,desc"), api("/motorbikes?page=0&size=3&sort=id,desc")]);
    document.querySelector("#nearRoutes").innerHTML = (routes.content || []).slice(0, 4).map(r => `<a class="compact-item" data-open-route="${r.id}" href="#explorar"><span class="avatar">↗</span><div>${escapeHtml(r.name)}<small>${r.distanceKm ? r.distanceKm.toFixed(1) + " km" : "Sin calcular"}</small></div></a>`).join("") || `<div class="compact-item"><span class="avatar">＋</span><div>Sin rutas<small>Crea tu primera ruta</small></div></div>`;
    document.querySelector("#garageSummary").innerHTML = (bikes.content || []).slice(0, 3).map(b => `<div class="compact-item"><span class="avatar">🏍</span><div>${escapeHtml(b.brand)} ${escapeHtml(b.model)}<small>${b.year}</small></div></div>`).join("") || `<div class="compact-item"><span class="avatar">＋</span><div>Garaje vacío<small>Añade tu moto</small></div></div>`;
  } catch (_) { }
}

document.querySelector("#loginForm").addEventListener("submit", async event => {
  event.preventDefault();
  const loginForm = event.currentTarget;
  const form = new FormData(loginForm);
  const errorElement = document.querySelector("#loginError");
  errorElement.textContent = "";
  try {
    const result = await api("/auth/login", {
      method: "POST",
      body: JSON.stringify({ email: form.get("email"), password: form.get("password") })
    });
    storeSession(result);
    if (loginDialog.open) loginDialog.close();
    if (loginForm) loginForm.reset();
    updateUser();
    refreshSidebarData();
    toast("Sesión iniciada");
    renderPage();
  } catch (error) {
    errorElement.textContent = error.message;
  }
});

document.addEventListener("click", event => {
  const target = event.target.closest("button,a"); if (!target) return;
  if (target.id === "sidebarCreate") location.hash = "#crear";
  if (target.id === "sidebarUser" && !isAuthenticated()) loginDialog.showModal();
  if (target.id === "openLogin") loginDialog.showModal();
  if (target.id === "quickPost") createPublication();
  if (target.dataset.go) location.hash = `#${target.dataset.go}`;
  if (target.dataset.openRoute) openRoute(Number(target.dataset.openRoute));
  if (target.dataset.comment) openComments(Number(target.dataset.comment));
  if (target.dataset.share) navigator.clipboard?.writeText(location.href).then(() => toast("Enlace copiado"));
  if (target.dataset.profileTab) showProfileTab(target.dataset.profileTab);
  if (target.id === "createRoute") createRouteDraft();
  if (target.id === "recalculateRoute") api(`/routes/${currentRouteId}/calculate`, { method: "POST" }).then(result => { toast(`Distancia: ${result.distanceKm?.toFixed(1) || 0} km`); openRoute(currentRouteId); }).catch(error => toast(error.message));
  if (target.dataset.removePoint) { const i = Number(target.dataset.removePoint); routeDraft.waypoints.splice(i, 1); window.draftMarkers[i]?.remove(); window.draftMarkers.splice(i, 1); renderWaypoints(); }
  if (target.id === "clearDraft") { routeDraft.waypoints = []; window.draftMarkers?.forEach(m => m.remove()); window.draftMarkers = []; renderWaypoints(); }
  if (target.id === "addBike") addMotorbike();
});

window.addEventListener("hashchange", renderPage);
updateUser(); refreshSidebarData(); renderPage();
