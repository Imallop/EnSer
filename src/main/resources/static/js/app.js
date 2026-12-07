const API = "";
const tokenKey = "rutalibre_token";
const userKey = "rutalibre_user";
const refreshKey = "rutalibre_refresh";
let refreshInFlight = null;
let session = JSON.parse(localStorage.getItem(userKey) || "null");
let routeDraft = { routeId: null, waypoints: [] };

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

function pageHeader(title, subtitle = '', actions = '') {
  return `<header class="page-top"><div><span class="eyebrow">MOTORHOME / ${escapeHtml(t(title).toUpperCase())}</span><h1>${escapeHtml(t(title))}</h1>${subtitle ? `<p>${escapeHtml(t(subtitle))}</p>` : ''}</div><div class="top-actions">${actions}</div></header>`;
}
const $ = selector => document.querySelector(selector);
const dialog = $('#editorDialog');
const colors = { blue: '#8bd5ff', red: '#ff9c9c', green: '#9be0b4', violet: '#c4b0ff', orange: '#ffbd8a', pink: '#f5abe2' };
const colorNames = { blue: 'Azul', red: 'Rojo', green: 'Verde', violet: 'Violeta', orange: 'Naranja', pink: 'Rosa' };
let preferences;
try { preferences = JSON.parse(localStorage.getItem('motorhome_preferences') || '{}'); } catch { preferences = {}; }
let currentMap = null, mapLayers = [], poiLayer = null, lineLayer = null;
let currentView = 0, currentPost = null, currentPlaces = [], addressResults = [];
let searchQuery = '', profileTab = 'publications', profileUsername = null;
let editorBusy = false, composerPhoto = null, composerExisting = null;
let previousHash = location.hash;
let bikePhoto = null;
let profilePhoto = null;
let feedFollowing = false;
let routesFollowing = false;
let registrationMode = false;
let selectedPoint = null;
let commentsRequest = 0;
const placeTypes = ['PASS_THROUGH', 'PUBLIC_POI', 'PRIVATE_POI'];
let selectedPlaceTypes = new Set(placeTypes);
let mapPlacesRequest = 0;
let placesRequest = 0;
let routeDirty = false;
const defaultOptions = { useHighways: 0, useTolls: 0, useTrails: 0, useCurvature: 0.8, useLivingStreets: 0, useTracks: 0, useFerry: 0, topSpeed: 90 };
const icons = {
 home: '<path d="m3 10 9-7 9 7v10a1 1 0 0 1-1 1h-5v-7H9v7H4a1 1 0 0 1-1-1Z"/>',
 compass: '<circle cx="12" cy="12" r="9"/><path d="m16 8-2 6-6 2 2-6Z"/>',
 search: '<circle cx="10.5" cy="10.5" r="6.5"/><path d="m16 16 5 5"/>',
 route: '<circle cx="5" cy="5" r="2"/><circle cx="19" cy="19" r="2"/><path d="M7 5h8a4 4 0 0 1 0 8H9a3 3 0 0 0 0 6h8"/>',
 pin: '<path d="M19 10c0 6-7 11-7 11S5 16 5 10a7 7 0 1 1 14 0Z"/><circle cx="12" cy="10" r="2"/>',
 user: '<circle cx="12" cy="8" r="4"/><path d="M4 21v-2a8 8 0 0 1 16 0v2"/>',
 plus: '<path d="M12 5v14M5 12h14"/>',
 settings: '<path d="m9 3-.8 2-2 .9-2-.3-2 3.4 1.4 1.6v2.8L2.2 15l2 3.4 2-.3 2 .9.8 2h4l.8-2 2-.9 2 .3 2-3.4-1.4-1.6v-2.8l1.4-1.6-2-3.4-2 .3-2-.9-.8-2Z"/><circle cx="11" cy="12" r="3"/>',
 arrow: '<path d="M4 12h16m-6-6 6 6-6 6"/>', back:'<path d="m14 5-7 7 7 7"/>',
 comment:'<path d="M21 11a9 9 0 0 1-9 9H4l-2 2V11a9 9 0 0 1 19 0Z"/>',
 edit:'<path d="m15 4 5 5M3 21l5-1L21 7a2 2 0 0 0-5-5L3 15Z"/>',
 bike:'<circle cx="5" cy="16" r="4"/><circle cx="19" cy="16" r="4"/><path d="m8 6 4 10H5l5-7h7l-2-5h-3"/>',
 photo:'<rect x="3" y="3" width="18" height="18" rx="3"/><circle cx="8" cy="8" r="2"/><path d="m3 17 6-6 4 4 3-3 5 5"/>',
 globe:'<circle cx="12" cy="12" r="9"/><ellipse cx="12" cy="12" rx="4" ry="9"/><path d="M3 12h18"/>',
 lock:'<rect x="5" y="10" width="14" height="11" rx="2"/><path d="M8 10V7a4 4 0 0 1 8 0v3"/>',
 logout:'<path d="M10 3H4v18h6M10 12h11m-4-4 4 4-4 4"/>',
 trash:'<path d="M3 6h18M9 6V3h6v3M5 6l1 15h12l1-15M10 10v7m4-7v7"/>',
 check:'<path d="m4 12 5 5L20 6"/>', heart:'<path d="M20 5c-3-3-7-1-8 1-1-2-5-4-8-1-5 5 8 15 8 15S25 10 20 5Z"/>',
 bookmark:'<path d="M6 4h12v17l-6-4-6 4z"/>',
 clock:'<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>'
};
function icon(name) { return `<svg class="icon" viewBox="0 0 24 24" aria-hidden="true">${icons[name] || icons.route}</svg>`; }
function t(text) { return preferences.language === 'gl' ? (galician[text] || text) : text; }
function translate(root = document) {
  if (preferences.language !== 'gl') return;
  const walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT);
  while (walker.nextNode()) {
    const node = walker.currentNode, text = node.nodeValue.trim();
    if (!node.parentElement?.closest('script,style,[data-user-text]') && galician[text]) node.nodeValue = node.nodeValue.replace(text, galician[text]);
  }
  root.querySelectorAll?.('[placeholder],[aria-label]').forEach(el => ['placeholder', 'aria-label'].forEach(attr => {
    const value = el.getAttribute(attr); if (galician[value]) el.setAttribute(attr, galician[value]);
  }));
}
function applyPreferences() {
  const accent = colors[preferences.color] || colors.blue;
  document.documentElement.style.setProperty('--accent', accent);
  document.documentElement.style.setProperty('--font-scale', ['1','1.1','1.2'].includes(preferences.fontSize) ? preferences.fontSize : '1');
  document.documentElement.dataset.theme = preferences.theme === 'light' ? 'light' : 'dark';
  document.documentElement.lang = preferences.language === 'gl' ? 'gl' : 'es';
  document.querySelector('meta[name=theme-color]').content = preferences.theme === 'light' ? '#f4f6f7' : '#080a0c';
}
function escapeHtml(value = '') { return String(value ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c])); }
function toast(message) {
  const el = document.createElement('div'); el.className='toast'; el.textContent=t(message);
  $('#toastRegion').append(el); setTimeout(() => el.remove(), 5500);
}
function isAuthenticated() { return Boolean(localStorage.getItem(tokenKey)); }
function requireAuth() { if (isAuthenticated()) return true; loginDialog.showModal(); return false; }
function updateUser() {
  $('#sidebarName').textContent = session?.name || t('Invitado');
  $('#sidebarHandle').textContent = session?.id ? '@'+session.id : t('Inicia sesión');
  $('#sidebarAvatar').textContent = (session?.name || 'M').charAt(0).toUpperCase();
}
function logout(show = true) {
  const refreshToken=localStorage.getItem(refreshKey);
  localStorage.removeItem(tokenKey); localStorage.removeItem(refreshKey); localStorage.removeItem(userKey); session=null;
  if(refreshToken) fetch(API+'/auth/logout',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({refreshToken})})
    .catch(()=>{if(show)toast('Sesión cerrada en este navegador; no se pudo revocar en el servidor');});
  updateUser(); if(show)toast('Sesión cerrada'); dialog.close(); setAuthMode(false); navigate('#inicio'); if(!loginDialog.open)loginDialog.showModal();
}
function setAuthMode(register) {
  registrationMode = register;
  const form = $('#loginForm');
  $('#registrationFields').hidden = !register;
  $('#registrationFields').querySelectorAll('input').forEach(input => {input.disabled = !register; input.required = register;});
  form.querySelector('[name=password]').autocomplete = register ? 'new-password' : 'current-password';
  form.querySelector('[name=password]').minLength = register ? 8 : 1;
  form.querySelector('[type=submit]').textContent = t(register ? 'Registrarse' : 'Iniciar sesión');
  form.querySelector('[data-action=auth-mode]').textContent = t(register ? 'Ya tengo cuenta' : 'Crear una cuenta');
  $('#loginError').textContent = '';
}
function avatar(profile) {
  const photo = photoUrl(profile.photo);
  return photo ? `<img src="${photo}" alt="Foto de perfil" loading="lazy">` : escapeHtml(profile.name?.charAt(0)||'M');
}
function date(value) { return new Date(value).toLocaleDateString(preferences.language === 'gl' ? 'gl-ES':'es-ES',{day:'numeric',month:'short',year:'numeric'}); }
function distance(value) { return value == null ? t('Sin calcular') : `${Number(value).toFixed(1)} km`; }
function duration(value) { if(value==null)return '—'; const m=Math.round(value/60);return m>=60?`${Math.floor(m/60)} h ${m%60} min`:`${m} min`; }
function empty(title, text, action='') { return `<div class="empty-state">${icon('route')}<h2>${escapeHtml(t(title))}</h2><p>${escapeHtml(t(text))}</p>${action}</div>`; }
function own(username) { return session?.id === username; }
function action(name, label, extra='', style='') { return `<button type="button" class="${style}" data-action="${name}" ${extra}>${escapeHtml(t(label))}</button>`; }
function photoUrl(photo) {
  if(typeof photo!=='string'|| !/^[A-Za-z0-9+/=]+$/.test(photo))return '';
  let mime=photo.startsWith('/9j/')?'image/jpeg':photo.startsWith('iVBOR')?'image/png':photo.startsWith('UklGR')?'image/webp':null;
  return mime ? `data:${mime};base64,${photo}` : '';
}
function postCard(post, saved=false) {
  const image=photoUrl(post.photo);
  const bike=post.motorbike;
  const bikeCard=bike?`<a class="post-bike" href="#moto/${bike.id}">${photoUrl(bike.photo)?`<img src="${photoUrl(bike.photo)}" alt="${escapeHtml(bike.brand+' '+bike.model)}" loading="lazy">`:icon('bike')}<span><small>${t('Moto de la salida')}</small><b data-user-text>${escapeHtml(bike.brand)} ${escapeHtml(bike.model)}</b>${bike.year?`<small>${bike.year}</small>`:''}</span>${icon('arrow')}</a>`:'';
  const route=post.routeId?`<div class="post-slide route-art"><div class="route-preview-map" data-route-preview="${post.routeId}" data-preview-state="pending" aria-hidden="true"></div><span class="route-preview-status">${t('Cargando mapa…')}</span><a class="route-preview-link" href="#ruta/${post.routeId}" aria-label="${t('Ver ruta')}"></a><a class="route-preview-attribution" href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener noreferrer">© OpenStreetMap</a></div>`:'';
  const media=image||route?`<div class="post-gallery">${image&&route?`<button class="gallery-prev" data-action="post-slide" data-step="-1" aria-label="Anterior">‹</button><button class="gallery-next" data-action="post-slide" data-step="1" aria-label="Siguiente">›</button>`:''}<div class="post-slides" tabindex="0" aria-label="Foto y ruta">${image?`<div class="post-slide"><img class="post-photo" src="${image}" loading="lazy" alt="Fotografía de la publicación"></div>`:''}${route}</div></div>`:'';
  return `<article class="post" data-post="${post.id}"><header class="post-head"><a class="avatar" href="#perfil/${encodeURIComponent(post.authorUsername)}">${escapeHtml(post.authorUsername?.charAt(0).toUpperCase())}</a><div class="meta"><a href="#perfil/${encodeURIComponent(post.authorUsername)}"><b data-user-text>@${escapeHtml(post.authorUsername)}</b></a><small>${date(post.createdAt)}</small></div>${own(post.authorUsername)?action('edit-post','Editar',`data-id="${post.id}"`,'small ghost'):''}</header><div class="post-body"><h3 data-user-text>${escapeHtml(post.title)}</h3><p data-user-text>${escapeHtml(post.content)}</p></div>${media}${post.routeId?`<a class="post-route" href="#ruta/${post.routeId}">${icon('route')}<span>${t('Ruta vinculada')} · #${post.routeId}</span>${icon('arrow')}</a>`:''}${bikeCard}<footer class="post-footer">${action(saved?'remove-saved-publication':'save-publication',saved?'Quitar de publicaciones guardadas':'Guardar publicación',`data-id="${post.id}"`)}<button data-action="comments" data-id="${post.id}">${icon('comment')}${t('Comentarios')}</button><button data-action="share" data-id="${post.id}">${icon('arrow')}${t('Compartir')}</button></footer><section class="post-comments" data-comments="${post.id}" hidden></section></article>`;
}
function routeCard(route, saved=false) {
  return `<article class="card route-card"><div class="route-art"><div class="route-preview-map" ${route.calculated?`data-route-preview="${route.id}" data-preview-state="pending"`:''} aria-hidden="true"></div><span class="route-preview-status">${route.calculated?t('Cargando mapa…'):t('Sin calcular')}</span><a class="route-preview-link" href="#ruta/${route.id}" aria-label="${escapeHtml(t('Ver ruta')+': '+route.name)}"></a><span class="tag">${route.privateRoute?t('Privada'):t('Pública')}</span>${route.calculated?`<a class="route-preview-attribution" href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener noreferrer">© OpenStreetMap</a>`:''}</div><div class="route-info"><h3 data-user-text>${escapeHtml(route.name)}</h3><p><a href="#perfil/${encodeURIComponent(route.ownerUsername)}" data-user-text>@${escapeHtml(route.ownerUsername)}</a></p><div class="route-meta"><span><strong>${distance(route.distanceKm)}</strong></span><span>${duration(route.durationSeconds)}</span></div><div class="actions"><a class="button" href="#ruta/${route.id}">${t('Ver ruta')} ↗</a>${action(saved?'remove-saved-route':'save-route-bookmark',saved?'Quitar de rutas guardadas':'Guardar ruta',`data-id="${route.id}"`,'small ghost')}${own(route.ownerUsername)?`<a class="muted small" href="#editar/${route.id}">${t('Editar')}</a>${action('delete-route','Eliminar ruta',`data-id="${route.id}"`,'small danger')}`:''}</div></div></article>`;
}
// Cada miniatura tiene su propio mapa; nunca sustituye al mapa del editor.
const routePreviewMaps = new Map();
let routePreviewObserver = null;

function clearRoutePreviews() {
  routePreviewObserver?.disconnect();
  routePreviewMaps.forEach(map => map.remove());
  routePreviewMaps.clear();
}

function observeRoutePreviews(root = main) {
  routePreviewObserver?.disconnect();
  for (const [element, map] of routePreviewMaps) {
    if (!element.isConnected) { map.remove(); routePreviewMaps.delete(element); }
  }
  const pending = root.querySelectorAll('[data-route-preview][data-preview-state="pending"]');
  if (typeof IntersectionObserver === 'undefined') {
    pending.forEach(element => { void loadRoutePreview(element); });
    return;
  }
  routePreviewObserver = new IntersectionObserver(entries => {
    for (const entry of entries) {
      if (!entry.isIntersecting) continue;
      routePreviewObserver.unobserve(entry.target);
      void loadRoutePreview(entry.target);
    }
  }, { rootMargin: '100px' });
  pending.forEach(element => routePreviewObserver.observe(element));
}

async function loadRoutePreview(element) {
  if (!element.isConnected || element.dataset.previewState !== 'pending') return;
  element.dataset.previewState = 'loading';
  const view = currentView;
  const status = element.parentElement.querySelector('.route-preview-status');
  try {
    if (!window.L) throw new Error('Mapa no disponible');
    const geometry = await api(`/routes/${element.dataset.routePreview}/geometry`);
    if (!element.isConnected || view !== currentView) return;
    if (geometry.type !== 'LineString' || geometry.coordinates?.length < 2) throw new Error('Sin geometría');
    const map = L.map(element, {
      zoomControl: false, attributionControl: false, dragging: false,
      scrollWheelZoom: false, doubleClickZoom: false, touchZoom: false,
      boxZoom: false, keyboard: false, zoomAnimation: false, fadeAnimation: false
    });
    routePreviewMaps.set(element, map);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', { maxZoom: 19 }).addTo(map);
    const line = L.geoJSON(geometry, {
      interactive: false,
      style: { color: colors[preferences.color] || colors.blue, weight: 4, opacity: 1 }
    }).addTo(map);
    map.fitBounds(line.getBounds(), { padding: [18, 18], maxZoom: 14, animate: false });
    status.hidden = true;
    element.dataset.previewState = 'ready';
  } catch (error) {
    routePreviewMaps.get(element)?.remove();
    routePreviewMaps.delete(element);
    if (!element.isConnected || view !== currentView) return;
    element.dataset.previewState = 'error';
    status.textContent = t('Vista previa no disponible');
  }
}

function bikeCard(bike) {
  const specs=[bike.displacementCc == null ? null : `${bike.displacementCc} cc`,
    bike.powerCv == null ? null : `${bike.powerCv} CV`].filter(Boolean).join(' · ');
  return `<article class="card bike-card"><a class="bike-card-main" href="#moto/${bike.id}" aria-label="${escapeHtml(bike.brand+' '+bike.model)}">${photoUrl(bike.photo)?`<img class="bike-photo" src="${photoUrl(bike.photo)}" alt="${escapeHtml(bike.brand+' '+bike.model)}" loading="lazy">`:`<span class="bike-icon">${icon('bike')}</span>`}<div class="info"><h3 data-user-text>${escapeHtml(bike.brand)} ${escapeHtml(bike.model)}</h3><p>${bike.year || '—'}${specs?' · '+escapeHtml(specs):''}</p><small class="bike-view">${t('Ver ficha')} ↗</small></div></a>${own(bike.ownerUsername)?action('edit-bike','Editar',`data-id="${bike.id}"`,'small ghost'):''}</article>`;
}
function optionalNumber(value) { return value == null || String(value).trim() === '' ? null : Number(value); }
function specification(label,value,unit='') {
  return `<div><dt>${escapeHtml(t(label))}</dt><dd data-user-text>${value == null || value === '' ? escapeHtml(t('Sin especificar')) : escapeHtml(value)+(unit?' '+unit:'')}</dd></div>`;
}
async function renderBike(id,view) {
  const bike=await api(`/motorbikes/${id}`);if(view!==currentView)return;
  const image=photoUrl(bike.photo);
  main.innerHTML=pageHeader('Garaje','',`<a class="button" href="#perfil/${encodeURIComponent(bike.ownerUsername)}/motorbikes">${t('Volver al garaje')}</a>${own(bike.ownerUsername)?action('edit-bike','Editar',`data-id="${bike.id}"`,'primary'):''}`)+
    `<section class="bike-detail"><div class="bike-detail-photo">${image?`<img src="${image}" alt="${escapeHtml(bike.brand+' '+bike.model)}">`:`<div class="bike-no-photo">${icon('bike')}<p>${t('Sin foto')}</p></div>`}</div><div class="card bike-detail-info"><span class="eyebrow">${t('Ficha de la moto')}</span><h1 data-user-text>${escapeHtml(bike.brand)} ${escapeHtml(bike.model)}</h1><a class="muted" href="#perfil/${encodeURIComponent(bike.ownerUsername)}" data-user-text>@${escapeHtml(bike.ownerUsername)}</a><dl class="bike-specs">${specification('Marca',bike.brand)}${specification('Modelo',bike.model)}${specification('Año',bike.year)}${specification('Categoría',bike.category)}${specification('Cilindrada',bike.displacementCc,'cc')}${specification('Potencia',bike.powerCv,'CV')}${specification('Peso',bike.weightKg,'kg')}</dl></div></section>${bike.description?`<section class="card bike-description"><h2>${t('Descripción')}</h2><p data-user-text>${escapeHtml(bike.description)}</p></section>`:''}`;
}
function addMore(data, target, type) {
  const info=data.page || {}, page=info.number ?? data.number ?? 0, total=info.totalPages ?? data.totalPages ?? 1;
  const previous=target.parentElement.querySelector('.load-more'); previous?.remove();
  if(page+1<total) target.insertAdjacentHTML('afterend',`<div class="load-more">${action('more','Cargar más',`data-kind="${type}" data-page="${page+1}"`)}</div>`);
}
function navigate(hash) {
  // hashchange renderiza las pantallas nuevas; si ya estamos ahí, basta con recargarla una vez.
  if (location.hash === hash) return renderPage();
  location.hash = hash;
}

function clearMap() {
  currentMap?.remove();
  currentMap = null;
  mapLayers = [];
  poiLayer = null;
  lineLayer = null;
}

async function renderPage() {
  // Cada pantalla tiene un número para descartar respuestas que llegan después de navegar.
  const view=++currentView;
  clearRoutePreviews();
  selectedPoint=null;
  clearMap();
  const [page,id,tab]=(location.hash.slice(1)||'inicio').split('/');
  const section=page==='editar'?'crear':page==='ruta'?'explorar':page==='moto'?'perfil':page;
  document.querySelectorAll('[data-route]').forEach(el=>{el.classList.toggle('active',el.dataset.route===section);if(el.dataset.route===section)el.setAttribute('aria-current','page');else el.removeAttribute('aria-current');});
  main.classList.toggle('map-page',page==='crear'||page==='editar');
  main.innerHTML='<div class="loading" role="status">Cargando…</div>';
  try {
    if(!isAuthenticated()){
      main.innerHTML=pageHeader('Motorhome','La carretera se disfruta más en compañía.')+empty('Tu próxima escapada empieza aquí.','Inicia sesión para descubrir publicaciones, crear rutas y guardar tus lugares.',action('login','Iniciar sesión','','primary'));
    } else if(page==='inicio') await renderHome(view);
    else if(page==='explorar') await renderExplore(view);
    else if(page==='seguidores'||page==='siguiendo') await renderConnections(id||session.id,page==='seguidores'?'followers':'following',view);
    else if(page==='personas') await renderPeople(view);
    else if(page==='publicacion') await renderPublication(Number(id),view);
    else if(page==='moto') await renderBike(Number(id),view);
    else if(page==='perfil') await renderProfile(id||session.id,tab||'publications',view);
    else if(page==='crear'||page==='editar') await renderPlanner(page==='editar'?Number(id):null,view);
    else if(page==='ruta') await renderRoute(Number(id),view);
    else if(page==='lugares') await renderPlaces(view);
    else if(page==='ajustes') renderSettings();
    else location.hash='#inicio';
    if(view===currentView){translate(main); main.focus({preventScroll:true});}
  }catch(error){if(view===currentView)main.innerHTML=pageHeader('Motorhome')+empty('No se pudo cargar',error.message,action('retry','Reintentar'));}
}
async function renderPublication(id,view) {
  const post=await api(`/publications/${id}`);if(view!==currentView)return;
  main.innerHTML=`<div class="content-narrow">${pageHeader('Publicación','',`<a class="button" href="#inicio">${t('Atrás')}</a>`)}${postCard(post)}</div>`;observeRoutePreviews(main);
}
async function renderHome(view) {
  main.innerHTML=`<div class="content-narrow">${pageHeader('Inicio','La carretera se disfruta más en compañía.',`<a class="settings-link" href="#ajustes" aria-label="Ajustes">${icon('settings')}</a>`)}<div class="subnav"><button data-action="feed-all" class="${!feedFollowing?'active':''}">Publicaciones</button><button data-action="feed-following" class="${feedFollowing?'active':''}">Siguiendo</button></div><div class="feed-intro"><span class="avatar">${escapeHtml(session.name?.charAt(0)||'M')}</span><button class="compose-trigger" data-action="compose">¿Qué hay después de la próxima curva?</button>${icon('photo')}</div><div id="feedItems"></div></div>`;
  await loadFeed(0,view);
}
async function loadFeed(page,view=currentView) {
  const data=await api(`${feedFollowing?'/users/me/feed':'/publications'}?page=${page}&size=10&sort=createdAt,desc`);
  if(view!==currentView)return;
  const target=$('#feedItems');if(!target)return;
  if(!page)target.innerHTML='';
  target.insertAdjacentHTML('beforeend',data.content.length?data.content.map(post=>postCard(post)).join(''):empty('La primera historia puede ser la tuya.','Publica una foto, cuenta una salida o comparte una ruta.',action('compose','Crear publicación','','primary')));
  addMore(data,target,'feed'); translate(target);observeRoutePreviews(main);
}
async function renderExplore(view) {
  main.innerHTML=pageHeader('Explorar rutas','Encuentra un nuevo camino para tu próxima salida.',`<a class="primary button" href="#crear">＋ ${t('Crear ruta')}</a>`)+`<nav class="subnav"><button data-action="routes-all" class="${!routesFollowing?'active':''}">Todas las rutas</button><button data-action="routes-following" class="${routesFollowing?'active':''}">Siguiendo</button></nav><form id="routeSearch" class="search-form" ${routesFollowing?'hidden':''}><input name="q" placeholder="Nombre de la ruta…" maxlength="100" value="${escapeHtml(searchQuery)}" aria-label="Buscar rutas"><button type="submit">${icon('search')}${t('Buscar')}</button></form><div class="grid" id="routeItems"></div>`;
  await loadRoutes(0,view);
}
async function loadRoutes(page,view=currentView) {
  const data=await api(`${routesFollowing?'/users/me/following-routes':'/routes'}?q=${encodeURIComponent(searchQuery)}&page=${page}&size=12&sort=createdAt,desc`);if(view!==currentView)return;
  const target=$('#routeItems');if(!target)return;if(!page)target.innerHTML='';
  target.insertAdjacentHTML('beforeend',data.content.length?data.content.map(route=>routeCard(route)).join(''):empty('Sin rutas por aquí.','Prueba otra búsqueda o crea tu propia ruta.'));
  addMore(data,target,'routes');translate(target);observeRoutePreviews(main);
}
async function renderPeople(view) {
  main.innerHTML=pageHeader('Buscar personas','Descubre a quienes comparten tu forma de viajar.')+`<form id="peopleSearch" class="search-form"><input name="q" placeholder="Nombre o usuario" maxlength="100" aria-label="Nombre o usuario"><button>${icon('search')}${t('Buscar')}</button></form><div id="peopleItems" class="people-list"></div>`;
  await loadPeople(0,'',view);
}
async function loadPeople(page,q,view=currentView) {
  const data=await api(`/users?q=${encodeURIComponent(q)}&page=${page}&size=15`);if(view!==currentView)return;
  const target=$('#peopleItems');if(!target)return;if(!page)target.innerHTML='';target.dataset.query=q;
  target.insertAdjacentHTML('beforeend',data.content.length?data.content.map(p=>`<a class="card person" href="#perfil/${encodeURIComponent(p.username)}"><span class="avatar">${avatar(p)}</span><div class="person-text"><b data-user-text>${escapeHtml(p.name)}</b><p data-user-text>@${escapeHtml(p.username)}</p>${p.description?`<p data-user-text>${escapeHtml(p.description)}</p>`:''}</div>${icon('arrow')}</a>`).join(''):empty('No encontramos a esa persona.','Prueba con su nombre o su usuario.'));
  addMore(data,target,'people');translate(target);
}
async function renderConnections(username,kind,view) {
  main.innerHTML=pageHeader(kind==='followers'?'Seguidores':'Siguiendo','@'+username,`<a class="button" href="#perfil/${encodeURIComponent(username)}">${t('Atrás')}</a>`)+`<div id="connectionItems" class="people-list" data-username="${escapeHtml(username)}" data-kind="${kind}"></div>`;
  await loadConnections(0,view);
}
async function loadConnections(page,view=currentView) {
  const target=$('#connectionItems');if(!target)return;
  const data=await api(`/users/${encodeURIComponent(target.dataset.username)}/${target.dataset.kind}?page=${page}&size=20`);
  if(view!==currentView||!target.isConnected)return;
  if(!page)target.innerHTML='';
  target.insertAdjacentHTML('beforeend',data.content.length?data.content.map(p=>`<a class="card person" href="#perfil/${encodeURIComponent(p.username)}"><span class="avatar">${avatar(p)}</span><div><b data-user-text>${escapeHtml(p.name)}</b><p data-user-text>@${escapeHtml(p.username)}</p></div></a>`).join(''):'<p class="muted">Todavía no hay usuarios en esta lista.</p>');
  addMore(data,target,'connections');translate(target);
}
async function renderProfile(username,tab,view) {
  const profile=await api(`/users/${encodeURIComponent(username)}`);if(view!==currentView)return;
  const follow=await api(`/users/${encodeURIComponent(username)}/follow`);if(view!==currentView)return;
  const mine=own(username);
  profileUsername=username;profileTab=['publications','routes','motorbikes','saved-publications','saved-routes'].includes(tab)&&(!['saved-publications','saved-routes'].includes(tab)||mine)?tab:'publications';
  main.innerHTML=pageHeader(mine?'Mi perfil':'Perfil','',`<a class="settings-link" href="#ajustes" aria-label="Ajustes">${icon('settings')}</a>`)+`<section class="profile-header"><span class="avatar profile-avatar">${avatar(profile)}</span><div class="info"><h1 data-user-text>${escapeHtml(profile.name)}</h1><span class="muted" data-user-text>@${escapeHtml(profile.username)}</span><p data-user-text>${escapeHtml(profile.description||'')}</p><p><a href="#seguidores/${encodeURIComponent(username)}">${follow.followers} seguidores</a> · <a href="#siguiendo/${encodeURIComponent(username)}">${follow.followed} siguiendo</a></p>${!mine?action('follow',follow.following?'Dejar de seguir':'Seguir',`data-username="${escapeHtml(username)}" data-following="${follow.following}"`,'primary'):''}${mine?`<div class="actions">${action('edit-profile','Editar perfil')}${action('logout','Cerrar sesión','','ghost')}</div>`:''}</div></section><nav class="subnav" aria-label="Secciones del perfil">${[['publications','Publicaciones'],['routes','Rutas'],['motorbikes','Garaje'],...(mine?[['saved-publications','Publicaciones guardadas'],['saved-routes','Rutas guardadas']]:[])].map(([key,title])=>`<a class="${profileTab===key?'active':''}" href="#perfil/${encodeURIComponent(username)}/${key}">${t(title)}</a>`).join('')}</nav>${mine&&profileTab==='routes'?`<div class="actions profile-actions"><a class="primary button" href="#crear">${icon('plus')} ${t('Crear ruta')}</a></div>`:''}${mine&&profileTab==='motorbikes'?`<div class="actions">${action('add-bike','Añadir moto','','primary')}</div>`:''}<div id="profileItems" class="${['publications','saved-publications'].includes(profileTab)?'profile-post-grid':'grid'}"></div>`;
  await loadProfile(0,view);
}
async function loadProfile(page,view=currentView) {
  const path=profileTab==='saved-publications'?'/users/me/saved-publications':profileTab==='saved-routes'?'/users/me/saved-routes':`/users/${encodeURIComponent(profileUsername)}/${profileTab}`;
  const data=await api(`${path}?page=${page}&size=12&sort=id,desc`);if(view!==currentView)return;
  const target=$('#profileItems');if(!target)return;if(!page)target.innerHTML='';
  const renderer=profileTab==='publications'?postCard:profileTab==='routes'?routeCard:profileTab==='saved-publications'?post=>postCard(post,true):profileTab==='saved-routes'?route=>routeCard(route,true):bikeCard;
  const emptyState=profileTab==='saved-publications'
    ?empty('Todavía no guardaste publicaciones.','Guarda publicaciones desde el inicio para encontrarlas aquí.')
    :profileTab==='saved-routes'
      ?empty('Todavía no guardaste rutas.','Guarda cualquier ruta para encontrarla aquí.')
      :empty('Todavía no hay nada aquí.','Las publicaciones, rutas y motos aparecerán en su pestaña.');
  target.insertAdjacentHTML('beforeend',data.content.length?data.content.map(post=>renderer(post)).join(''):emptyState);
  addMore(data,target,'profile');translate(target);observeRoutePreviews(main);
}
function openDialog(html) { dialog.innerHTML=`<button type="button" class="dialog-close" data-close aria-label="Cerrar">×</button>${html}`;if(!dialog.open)dialog.showModal();translate(dialog); }
function formError(error,form) { let target=form.querySelector('.form-error');if(!target){target=document.createElement('p');target.className='form-error';form.append(target);}target.textContent=error.message; }
async function busy(form,task) {
  const submit=form.querySelector('[type=submit]');if(submit)submit.disabled=true;
  try{await task();}catch(e){formError(e,form);}finally{if(submit)submit.disabled=false;}
}
async function compose(post=null) {
  if(!requireAuth())return;
  composerExisting=post;composerPhoto=post?.photo||null;
  const data=await api(`/users/${encodeURIComponent(session.id)}/routes?size=100&sort=id,desc`);
  const bikes=[];
  for(let page=0,more=true;more;page++){
    const result=await api(`/users/${encodeURIComponent(session.id)}/motorbikes?size=100&page=${page}&sort=id,desc`);
    bikes.push(...result.content);more=page+1<(result.page?.totalPages||result.totalPages||1);
  }
  openDialog(`<span class="eyebrow">TU HISTORIA EN LA CARRETERA</span><h2>${post?'Editar publicación':'Crear publicación'}</h2><form id="publicationForm"><label>Título<input name="title" maxlength="255" required value="${escapeHtml(post?.title||'')}" placeholder="Una salida para recordar"></label><label>Texto<textarea name="content" maxlength="5000" required placeholder="Cuenta cómo fue el camino…">${escapeHtml(post?.content||'')}</textarea></label><label>Ruta vinculada<select name="routeId"><option value="">${t('Sin ruta vinculada')}</option>${data.content.filter(r=>!r.privateRoute).map(r=>`<option value="${r.id}" ${r.id===post?.routeId?'selected':''}>${escapeHtml(r.name)}</option>`).join('')}</select></label><label>Moto de la salida (opcional)<select name="motorbikeId"><option value="">${t('Sin especificar')}</option>${bikes.map(bike=>`<option value="${bike.id}" ${bike.id===post?.motorbike?.id?'selected':''}>${escapeHtml(bike.brand+' '+bike.model)}${bike.year?' · '+bike.year:''}</option>`).join('')}</select><small>Solo puedes vincular una moto de tu garaje.</small></label><label>Foto<input type="file" id="publicationPhoto" accept="image/jpeg,image/png,image/webp"><small>Una imagen · JPEG, PNG o WebP · máximo 2 MB</small></label><div id="photoPreview">${photoUrl(composerPhoto)?`<img class="photo-preview" src="${photoUrl(composerPhoto)}" alt="Vista previa">`:''}</div>${action('remove-photo','Quitar foto','','small ghost')}<p class="form-error" role="alert"></p><div class="actions"><button class="primary" type="submit">${t(post?'Guardar':'Publicar')}</button>${post?action('delete-post','Eliminar',`data-id="${post.id}"`,'danger'):''}</div></form>`);
}
async function readPhoto(file) {
  if(!file)return;
  if(file.size>2097152||!['image/jpeg','image/png','image/webp'].includes(file.type))throw new Error('Elige una imagen JPEG, PNG o WebP de hasta 2 MB');
  return new Promise((resolve,reject)=>{const reader=new FileReader();reader.onload=()=>resolve(String(reader.result).split(',')[1]);reader.onerror=()=>reject(new Error('No se pudo leer la imagen'));reader.readAsDataURL(file);});
}
function commentForm(id) {
  return `<form id="commentForm" class="comment-form" data-publication="${id}"><input name="content" maxlength="2000" placeholder="Escribe un comentario…" required aria-label="Comentario"><button type="submit" class="primary" aria-label="Enviar">${icon('arrow')}</button><p class="form-error" role="alert"></p></form>`;
}
async function openComments(id,force=false) {
  const request=++commentsRequest,view=currentView;
  const section=$(`[data-comments="${id}"]`);if(!section)return;
  if(!section.hidden&&!force){section.hidden=true;return;}
  document.querySelectorAll('.post-comments').forEach(el=>{el.hidden=true;});
  const post=await api(`/publications/${id}`);if(!section.isConnected||request!==commentsRequest||view!==currentView)return;currentPost=post;
  section.hidden=false;
  section.innerHTML=`<div id="commentItems"></div>${commentForm(id)}`;
  await loadComments(0);
}
async function loadComments(page) {
  const id=currentPost.id;
  const data=await api(`/publications/${id}/comments?page=${page}&size=15&sort=createdAt,desc`);
  const target=$('#commentItems');if(!target||currentPost.id!==id)return;if(!page)target.innerHTML='';
  target.insertAdjacentHTML('beforeend',data.content.length?data.content.map(c=>`<article class="comment"><a class="avatar" href="#perfil/${encodeURIComponent(c.authorUsername)}">${escapeHtml(c.authorUsername.charAt(0))}</a><div class="content"><a href="#perfil/${encodeURIComponent(c.authorUsername)}"><b data-user-text>@${escapeHtml(c.authorUsername)}</b></a><p data-user-text>${escapeHtml(c.content)}</p><small>${date(c.createdAt)}</small><div class="actions">${own(c.authorUsername)?action('edit-comment','Editar',`data-id="${c.id}"`,'small ghost'):''}${own(c.authorUsername)||own(currentPost.authorUsername)?action('delete-comment','Eliminar',`data-id="${c.id}"`,'small danger'):''}</div></div></article>`).join(''):'<p class="muted">Aún no hay comentarios. Abre la conversación.</p>');
  addMore(data,target,'comments');translate(target);
}
async function bikeEditor(id=null) {
  const bike=id?await api(`/motorbikes/${id}`):{};
  bikePhoto=bike.photo||null;
  openDialog(`<h2>${t(id?'Editar moto':'Añadir moto')}</h2><form id="bikeForm" data-id="${id||''}"><label>Marca<input name="brand" required maxlength="100" value="${escapeHtml(bike.brand||'')}"></label><label>Modelo<input name="model" required maxlength="100" value="${escapeHtml(bike.model||'')}"></label><label>Año<input name="year" type="number" min="1885" max="${new Date().getFullYear()+1}" required value="${bike.year||new Date().getFullYear()}"></label><div class="form-grid"><label>Cilindrada (cc)<input name="displacementCc" type="number" min="1" step="1" value="${bike.displacementCc??''}" placeholder="Opcional"></label><label>Potencia (CV)<input name="powerCv" type="number" min="0.01" step="any" value="${bike.powerCv??''}" placeholder="Opcional"></label><label>Peso (kg)<input name="weightKg" type="number" min="0.01" step="any" value="${bike.weightKg??''}" placeholder="Opcional"></label><label>Categoría<input name="category" maxlength="80" list="bikeCategories" value="${escapeHtml(bike.category||'')}" placeholder="Trail, naked, turismo…"><datalist id="bikeCategories">${['Naked','Trail','Deportiva','Turismo','Custom','Scooter','Enduro','Eléctrica','Otra'].map(c=>`<option value="${c}"></option>`).join('')}</datalist></label></div><label>Descripción<textarea name="description" maxlength="2000" placeholder="Cuéntanos algo sobre tu moto…">${escapeHtml(bike.description||'')}</textarea></label><label>Foto<input type="file" id="bikePhoto" accept="image/jpeg,image/png,image/webp"><small>Una imagen · JPEG, PNG o WebP · máximo 2 MB</small></label><div id="bikePhotoPreview">${photoUrl(bikePhoto)?`<img class="photo-preview" src="${photoUrl(bikePhoto)}" alt="Vista previa">`:''}</div>${action('remove-bike-photo','Quitar foto','','small ghost')}<p class="form-error" role="alert"></p><div class="actions"><button class="primary" type="submit">${t('Guardar')}</button>${id?action('delete-bike','Eliminar',`data-id="${id}"`,'danger'):''}</div></form>`);
}
function newDraft() { return {routeId:null,name:'',description:'',privateRoute:false,waypoints:[],options:{...defaultOptions},mode:'point',targetKm:100,bearing:0}; }
function draftKey(){return `motorhome_draft_${session?.id||'guest'}`;}
function persistDraft() { if(session)sessionStorage.setItem(draftKey(),JSON.stringify(routeDraft)); }
function collectDraft() {
  if(!$('#routeName'))return;
  routeDraft.name=$('#routeName').value;routeDraft.description=$('#routeDescription').value;
  routeDraft.privateRoute=$('#routePrivate').value==='true';
  for(const key of Object.keys(defaultOptions))if($('#'+key))routeDraft.options[key]=Number($('#'+key).value);
  persistDraft();
}
let previewRevision = 0;
function markDirty(invalidate = true) {
  if (invalidate) previewRevision++;
  routeDirty=true;collectDraft();
  if(invalidate && lineLayer){currentMap?.removeLayer(lineLayer);lineLayer=null;}
  if(invalidate && $('#mapSummary'))$('#mapSummary').classList.add('hidden');
  if($('#routeStatus'))$('#routeStatus').textContent='Cambios sin guardar';
}
async function renderPlanner(id,view) {
  clearMap();
  let response=null;
  if(id){
    const detail=await api(`/routes/${id}/detail`);if(view!==currentView)return;
    if(!own(detail.route.ownerUsername))throw new Error('Solo el propietario puede editar esta ruta');
    response=detail.route;
    routeDraft={...newDraft(),routeId:id,name:response.name,description:response.description||'',privateRoute:response.privateRoute,
      options:Object.fromEntries(Object.keys(defaultOptions).map(key=>[key,response[key]??defaultOptions[key]])),
      waypoints:detail.waypoints.map(p=>({lat:p.latitude,lng:p.longitude,placeId:p.placeId,name:p.name||'',description:p.description,type:p.type||'PASS_THROUGH',stop:p.type!=='PASS_THROUGH'}))};
  }else{
    try{routeDraft=JSON.parse(sessionStorage.getItem(draftKey())||'null')||newDraft();}catch{routeDraft=newDraft();}
  }
  routeDirty=false;
  main.innerHTML=pageHeader(id?'Editar ruta':'Crear ruta','Tu próxima escapada empieza aquí.',`${action('toggle-panel','Detalles','','mobile-panel-toggle')}${action('new-draft','Nueva ruta','','ghost')}`)+`<section class="planner"><div class="planner-panel" id="plannerPanel">
    <label>Nombre de la ruta<input id="routeName" maxlength="255" required value="${escapeHtml(routeDraft.name)}" placeholder="El nombre de tu próxima historia"></label>
    <div class="form-grid"><label>Privacidad<select id="routePrivate"><option value="false" ${!routeDraft.privateRoute?'selected':''}>${t('Pública')}</option><option value="true" ${routeDraft.privateRoute?'selected':''}>${t('Privada')}</option></select></label><label>Recorrido<select id="routeMode"><option value="point">${t('Entre dos puntos')}</option><option value="circular" ${routeDraft.mode==='circular'?'selected':''}>${t('Circular')}</option></select></label></div>
    <label>Descripción<textarea id="routeDescription" maxlength="2000" rows="2" placeholder="¿Qué hace especial este camino?">${escapeHtml(routeDraft.description)}</textarea></label>
    <details id="circularOptions" ${routeDraft.mode==='circular'?'open':''}><summary>Propuesta circular</summary><label>Kilómetros aproximados<input id="targetKm" type="number" min="10" max="1000" value="${routeDraft.targetKm||100}"></label><label>Dirección de salida<select id="bearing"><option value="0">Norte</option><option value="90">Este</option><option value="180">Sur</option><option value="270">Oeste</option></select></label>${action('generate-loop','Generar propuesta','','wide')}<p class="planner-note">Selecciona primero la salida. Se proponen puntos editables; los kilómetros reales dependen de las carreteras disponibles.</p></details>
    <h2>Puntos de la ruta <span class="muted" id="pointCount"></span></h2>
    <form id="addressSearch" class="search-form"><input name="q" placeholder="Buscar una dirección" minlength="3" maxlength="200" required aria-label="Buscar una dirección"><button type="submit" aria-label="Buscar">${icon('search')}</button></form><div id="addressResults" class="search-results"></div><small class="muted">Direcciones: Photon · © OpenStreetMap</small>
    <div id="waypointList" class="waypoint-list"></div><p class="planner-note">Pulsa en el mapa o añade un lugar. Arrastra los marcadores para ajustar el recorrido y usa las flechas para ordenar los puntos.</p>
    <label class="check"><input type="checkbox" id="showPublic" checked>Mostrar puntos públicos</label><label class="check"><input type="checkbox" id="showOwn" checked>Mostrar mis lugares</label>${action('save-map-place','Guardar lugar del mapa','','small ghost')}
    <details open><summary>Preferencias de ruta</summary><label>Estilo<select id="routePreset"><option value="custom">Personalizado</option><option value="escape">Escapada · curvas y carreteras secundarias</option><option value="direct">Directo · menos desvíos</option><option value="adventure">Aventura · permite pistas</option></select></label>
    ${rangeControl('useHighways','Autopistas',0,1,.1)}${rangeControl('useCurvature','Curvas',.5,1,.1)}${rangeControl('useTolls','Peajes',0,1,.1)}<p class="planner-note">En autopistas y peajes, 0 intenta evitarlos y 1 los favorece. En curvas, 0,5 es neutro y 1 aumenta la preferencia por carreteras rurales sinuosas.</p></details>
    <details><summary>Ajustes avanzados</summary>${rangeControl('useLivingStreets','Zonas residenciales',0,1,.1)}${rangeControl('useTrails','Superficies difíciles',0,1,.1)}${rangeControl('useTracks','Pistas y caminos',0,1,.1)}${rangeControl('useFerry','Ferris',0,1,.1)}<label>Velocidad de referencia<select id="topSpeed">${[...new Set([50,70,90,110,130,140,routeDraft.options.topSpeed])].sort((a,b)=>a-b).map(n=>`<option value="${n}" ${routeDraft.options.topSpeed===n?'selected':''}>${n} km/h</option>`).join('')}</select></label><p class="planner-note">La velocidad de referencia penaliza vías más rápidas; no filtra un límite legal exacto. Evitar zonas residenciales no equivale a excluir todas las ciudades. El estado del firme depende de los datos de OpenStreetMap. Las preferencias de curvas requieren una versión de Valhalla compatible.</p></details>
    <div class="planner-footer"><span class="planner-note" id="routeStatus">${routeDraft.routeId?'Ruta guardada · #'+routeDraft.routeId:'Borrador en este navegador'}</span>${action('preview-route','Calcular sin guardar','','wide')}${action('save-route','Guardar ruta','','wide ghost')}${action('calculate-route','Guardar y calcular','','wide primary')}<button type="button" class="danger" id="deletePlannerRoute" data-action="delete-route" data-id="${routeDraft.routeId||''}" ${routeDraft.routeId?'':'hidden'}>Eliminar ruta</button><a id="savedRouteLink" class="muted small" ${routeDraft.routeId?`href="#ruta/${routeDraft.routeId}"`:'hidden'}>${t('Ver ruta')} ↗</a></div>
    </div><div class="planner-map-wrap"><div id="routeMap" class="map-canvas" aria-label="Mapa de creación de rutas"></div><div class="map-caption"><span class="tag">${icon('route')} ORIGEN · PARADAS · DESTINO</span><span class="tag" id="mapMode">MOTO</span></div><div class="map-summary hidden" id="mapSummary"></div></div></section>`;
  if($('#bearing'))$('#bearing').value=String(routeDraft.bearing||0);
  initMap('routeMap');if(!currentMap)return;
  currentMap.on('click',event=>addPoint({lat:event.latlng.lat,lng:event.latlng.lng,name:'',type:'PASS_THROUGH'}));
  drawWaypoints();renderWaypoints();await loadMapPlaces(view);
  if(response?.calculated){const geometry=await api(`/routes/${id}/geometry`);if(view!==currentView)return;drawGeometry(geometry,response);}
  if(routeDraft.waypoints.length>1)fitPoints();
}
function rangeControl(key,label,min,max,step) {
  return `<label><span class="range-label">${t(label)}<output id="${key}Value">${routeDraft.options[key]}</output></span><input id="${key}" type="range" min="${min}" max="${max}" step="${step}" value="${routeDraft.options[key]}"></label>`;
}
function initMap(id) {
  const target=$('#'+id);if(!window.L){target.innerHTML=empty('No se pudo cargar el mapa.','Comprueba tu conexión y recarga la página.');return;}
  currentMap=L.map(id,{zoomControl:true}).setView([42.65,-7.95],8);
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:19,attribution:'© <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>'}).addTo(currentMap);
  setTimeout(()=>currentMap?.invalidateSize(),80);
}
function addPoint(point) {
  if(editorBusy)return;
  if(routeDraft.waypoints.length>=500)return toast('Máximo 500 puntos por ruta');
  routeDraft.waypoints.push({...point,stop:point.type!=='PASS_THROUGH'});markDirty();drawWaypoints();renderWaypoints();
}
function drawWaypoints() {
  if(!currentMap)return;
  mapLayers.forEach(layer=>currentMap.removeLayer(layer));mapLayers=[];
  routeDraft.waypoints.forEach((point,index)=>{
    const marker=L.marker([point.lat,point.lng],{draggable:true,icon:L.divIcon({className:'map-pin',html:String(index+1),iconSize:[28,28]})}).addTo(currentMap);
    marker.on('click',()=>selectPoint(index));
    marker.bindTooltip(escapeHtml(point.name||pointLabel(index)),{direction:'top'});
    marker.on('dragend',event=>{const value=event.target.getLatLng();point.lat=value.lat;point.lng=value.lng;point.placeId=null;point.type=point.stop?'PRIVATE_POI':'PASS_THROUGH';markDirty();renderWaypoints();});
    mapLayers.push(marker);
  });
}
function selectPoint(index) {
  selectedPoint=index;
  document.querySelectorAll('[data-select-point]').forEach(el=>el.classList.toggle('selected',Number(el.dataset.selectPoint)===index));
}
function removePoint(index) {
  if(editorBusy||index===null||index<0||index>=routeDraft.waypoints.length)return;
  routeDraft.waypoints.splice(index,1);selectedPoint=null;markDirty();drawWaypoints();renderWaypoints();
}
function pointLabel(index){return t(index===0?'Origen':index===routeDraft.waypoints.length-1?'Destino':'Parada')+(index>0&&index<routeDraft.waypoints.length-1?' '+index:'');}
function renderWaypoints() {
  const target=$('#waypointList');if(!target)return;
  $('#pointCount').textContent=`(${routeDraft.waypoints.length})`;
  target.innerHTML=routeDraft.waypoints.length?routeDraft.waypoints.map((point,index)=>`<div class="waypoint ${selectedPoint===index?'selected':''}" data-select-point="${index}" tabindex="0"><span class="number">${index+1}</span><div class="point-text"><b>${pointLabel(index)}</b><input aria-label="Nombre del punto ${index+1}" data-point-name="${index}" maxlength="255" value="${escapeHtml(point.name||'')}" ${point.type==='PUBLIC_POI'?'disabled':''} placeholder="Nombre opcional"><small>${point.lat.toFixed(5)}, ${point.lng.toFixed(5)}</small>${index>0&&index<routeDraft.waypoints.length-1?`<label class="check"><input type="checkbox" data-stop="${index}" ${point.stop?'checked':''} ${point.type==='PUBLIC_POI'?'disabled':''}> Parada</label>`:''}</div><div class="waypoint-actions"><button data-action="move-point" data-index="${index}" data-step="-1" aria-label="Subir punto" ${index===0?'disabled':''}>↑</button><button data-action="move-point" data-index="${index}" data-step="1" aria-label="Bajar punto" ${index===routeDraft.waypoints.length-1?'disabled':''}>↓</button><button data-action="remove-point" data-index="${index}" aria-label="Eliminar punto">×</button></div></div>`).join(''):'<p class="planner-note">Elige el origen en el mapa o busca una dirección.</p>';
  translate(target);
}
function fitPoints(){if(currentMap&&routeDraft.waypoints.length)currentMap.fitBounds(routeDraft.waypoints.map(p=>[p.lat,p.lng]),{padding:[35,35],maxZoom:13});}
function drawGeometry(geometry,route) {
  if(!currentMap)return;if(lineLayer)currentMap.removeLayer(lineLayer);
  lineLayer=L.geoJSON(geometry,{style:{color:colors[preferences.color]||colors.blue,weight:5,opacity:.9}}).addTo(currentMap);
  currentMap.fitBounds(lineLayer.getBounds(),{padding:[35,35]});
  if($('#mapSummary')){$('#mapSummary').classList.remove('hidden');$('#mapSummary').innerHTML=`<div><small>DISTANCIA</small><strong>${distance(route.distanceKm)}</strong></div><div><small>TIEMPO ESTIMADO</small><strong>${duration(route.durationSeconds)}</strong></div><span class="tag">${t('Calculada')}</span>`;}
}
async function loadMapPlaces(view=currentView) {
  const request = ++mapPlacesRequest;
  const types = $('#placesMap') ? selectedPlaceTypes : new Set(placeTypes);
  const loaded = [];
  try {
    let page = 0;
    let more = types.size > 0;
    while (more && loaded.length < 500) {
      const data = await api(`/places?size=100&page=${page}&sort=id,desc${placeTypeQuery(types)}`);
      if (request !== mapPlacesRequest || view !== currentView) return;
      loaded.push(...data.content);
      more = ++page < (data.page?.totalPages ?? data.totalPages ?? 1);
    }
    currentPlaces = loaded;
    drawMapPlaces();
    if (loaded.length >= 500) toast('Se muestran los 500 lugares más recientes');
  } catch (e) {
    if (request === mapPlacesRequest && view === currentView) toast('No se pudieron cargar los lugares: '+e.message);
  }
}
function drawMapPlaces() {
  if(!currentMap)return;if(poiLayer)currentMap.removeLayer(poiLayer);poiLayer=L.layerGroup().addTo(currentMap);
  const publicVisible=$('#showPublic')?.checked??true,ownVisible=$('#showOwn')?.checked??true;
  currentPlaces.filter(place=>(!$('#placesMap')||selectedPlaceTypes.has(place.type))&&(place.type==='PUBLIC_POI'?publicVisible:ownVisible)).forEach(place=>{
    const marker=L.marker([place.latitude,place.longitude],{placeId:place.id,icon:L.divIcon({className:'poi-pin',html:place.type==='PUBLIC_POI'?'◇':'•',iconSize:[26,26]})}).addTo(poiLayer);
    const content=document.createElement('div');content.innerHTML=`<b>${escapeHtml(place.name||'Lugar sin nombre')}</b><p>${escapeHtml(place.description||'')}</p><small>${escapeHtml(placeType(place.type))}</small><br><small>${place.latitude.toFixed(5)}, ${place.longitude.toFixed(5)}</small>`;
    if($('#plannerPanel')){const button=document.createElement('button');button.textContent='Añadir a la ruta';button.addEventListener('click',()=>{addPoint({lat:place.latitude,lng:place.longitude,placeId:place.id,name:place.name||'',type:place.type});currentMap.closePopup();});content.append(button);}
    if($('#placesMap') && place.type!=='PUBLIC_POI') {
      const edit=document.createElement('button');
      edit.type='button'; edit.textContent=t('Editar lugar');
      edit.addEventListener('click',async()=>{
        edit.disabled=true;
        try { await placeEditor(place.id); }
        catch(error) { toast(error.message); }
        finally { edit.disabled=false; }
      });
      content.append(edit);
    }
    marker.bindPopup(content);
  });
}
function destination(origin,km,bearing) {
  const a=km/6371,b=bearing*Math.PI/180,lat=origin.lat*Math.PI/180,lon=origin.lng*Math.PI/180;
  const phi=Math.asin(Math.sin(lat)*Math.cos(a)+Math.cos(lat)*Math.sin(a)*Math.cos(b));
  const lambda=lon+Math.atan2(Math.sin(b)*Math.sin(a)*Math.cos(lat),Math.cos(a)-Math.sin(lat)*Math.sin(phi));
  return {lat:phi*180/Math.PI,lng:((lambda*180/Math.PI+540)%360)-180,name:'',type:'PASS_THROUGH',stop:false};
}
function generateLoop() {
  if(!routeDraft.waypoints.length)return toast('Selecciona primero un punto de salida');
  const km=Number($('#targetKm').value),heading=Number($('#bearing').value);
  if(km<10||km>1000)return toast('Indica una distancia entre 10 y 1000 km');
  if(routeDraft.waypoints.length>1&&!confirm('¿Sustituir los puntos actuales por una propuesta circular?'))return;
  const start={...routeDraft.waypoints[0]};routeDraft.targetKm=km;routeDraft.bearing=heading;
  routeDraft.waypoints=[start,destination(start,km/3,heading-30),destination(start,km/3,heading+30),{...start}];
  markDirty();drawWaypoints();renderWaypoints();fitPoints();toast('Propuesta editable. Calcula para conocer la distancia real por carretera.');
}
function routePointsForCalculation() {
  const points = routeDraft.waypoints;
  if (routeDraft.mode !== 'circular' || points.length < 2) return points;
  const first = points[0], last = points.at(-1);
  const gap = Math.abs(first.lat - last.lat) + Math.abs(first.lng - last.lng);
  return gap > .00001 ? [...points, {...first}] : points;
}

async function previewRoute() {
  collectDraft();
  const points = routePointsForCalculation().map(p => ({latitude:p.lat, longitude:p.lng, stop:p.stop}));
  if (points.length < 2) return toast('Añade origen y destino');
  const view = currentView, revision = previewRevision;
  const result = await api('/routes/preview', {method:'POST', body:JSON.stringify({
    route:{name:'Borrador',privateRoute:true,...routeDraft.options}, points
  })});
  if (view === currentView && revision === previewRevision) drawGeometry(result.geometry,result);
}
async function saveRoute(calculate) {
  if(editorBusy)return;collectDraft();
  if(!routeDraft.name.trim())return toast('Escribe un nombre para la ruta');
  if(routeDraft.waypoints.length<2)return toast('Añade origen y destino');
  routeDraft.waypoints = routePointsForCalculation();
  editorBusy=true;$('#plannerPanel').querySelectorAll('button,input,select,textarea').forEach(el=>el.disabled=true);
  let saved=false;
  try {
    const payload={name:routeDraft.name.trim(),description:routeDraft.description,privateRoute:routeDraft.privateRoute,...routeDraft.options};
    const response=await api(routeDraft.routeId?`/routes/${routeDraft.routeId}`:'/routes',{method:routeDraft.routeId?'PUT':'POST',body:JSON.stringify(payload)});
    routeDraft.routeId=response.id;persistDraft();
    const ids=[];
    for(const point of routeDraft.waypoints){
      if(!point.placeId){const place=await api('/places',{method:'POST',body:JSON.stringify({latitude:point.lat,longitude:point.lng,type:point.stop?'PRIVATE_POI':'PASS_THROUGH',name:point.name||null,description:null})});point.placeId=place.id;persistDraft();}
      if(point.labelDirty && point.type!=='PUBLIC_POI') {
        await api(`/places/${point.placeId}`,{method:'PUT',body:JSON.stringify({latitude:point.lat,longitude:point.lng,type:point.stop?'PRIVATE_POI':'PASS_THROUGH',name:point.name||null,description:point.description||null})});
        point.labelDirty=false;
      }
      ids.push(point.placeId);
    }
    await api(`/routes/${response.id}/waypoints`,{method:'PUT',body:JSON.stringify({placeIds:ids})});saved=true;routeDirty=false;
    $('#routeStatus').textContent='Ruta guardada · #'+response.id;$('#savedRouteLink').hidden=false;$('#savedRouteLink').href='#ruta/'+response.id;
    const deleteButton=$('#deletePlannerRoute');
    if(deleteButton){deleteButton.hidden=false;deleteButton.dataset.id=response.id;}
    persistDraft();renderWaypoints();drawWaypoints();
    if(calculate){const result=await api(`/routes/${response.id}/calculate`,{method:'POST'});drawGeometry(await api(`/routes/${response.id}/geometry`),result);toast('Ruta guardada y calculada');}
    else toast('Ruta guardada. Puedes calcularla más tarde.');
  }catch(e){toast((saved?'Ruta guardada. El cálculo falló: ':routeDraft.routeId?'Ruta #'+routeDraft.routeId+' pendiente de completar: ':'')+e.message);}
  finally{editorBusy=false;$('#plannerPanel')?.querySelectorAll('button,input,select,textarea').forEach(el=>el.disabled=false);renderWaypoints();}
}
async function renderRoute(id,view) {
  clearMap();
  const detail=await api(`/routes/${id}/detail`);if(view!==currentView)return;const route=detail.route;
  main.innerHTML=pageHeader(route.name,`@${route.ownerUsername}`,`<a class="button" href="#explorar">${t('Atrás')}</a>${own(route.ownerUsername)?`<a class="primary button" href="#editar/${id}">${t('Editar ruta')}</a>`:''}`)+`<span class="tag">${route.privateRoute?t('Privada'):t('Pública')}</span><div class="stat-row"><div><strong>${distance(route.distanceKm)}</strong><small>Distancia calculada</small></div><div><strong>${duration(route.durationSeconds)}</strong><small>Tiempo estimado</small></div><div><strong>${detail.waypoints.length}</strong><small>Puntos de la ruta</small></div></div><p class="muted break-word" data-user-text>${escapeHtml(route.description||'')}</p><div id="detailMap" class="detail-map"></div><div class="detail-grid"><section><h2>Puntos de la ruta</h2>${detail.waypoints.map((p,i)=>`<div class="waypoint"><span class="number">${i+1}</span><div><b data-user-text>${escapeHtml(p.name||'Punto '+(i+1))}</b><small>${p.latitude.toFixed(5)}, ${p.longitude.toFixed(5)}</small></div></div>`).join('')}<h2 style="margin-top:30px">Publicaciones de esta ruta</h2><div id="routePublications"></div></section><aside class="card"><span class="eyebrow">A TU MANERA</span><h2>Preferencias</h2><p class="muted">Autopistas: ${route.useHighways}<br>Peajes: ${route.useTolls}<br>Curvas: ${route.useCurvature}<br>Velocidad de referencia: ${route.topSpeed} km/h</p>${action('save-route-bookmark','Guardar ruta',`data-id="${id}"`,'wide ghost')}${own(route.ownerUsername)&&!route.privateRoute?action('publish-route','Crear publicación',`data-id="${id}"`,'primary wide'):''}${own(route.ownerUsername)?`<div class="actions" style="margin-top:16px">${action('recalculate','Recalcular',`data-id="${id}"`)}${action('delete-route','Eliminar',`data-id="${id}"`,'danger')}</div>`:''}</aside></div>`;
  initMap('detailMap');
  if(currentMap){detail.waypoints.forEach((p,i)=>L.marker([p.latitude,p.longitude],{icon:L.divIcon({className:'map-pin',html:String(i+1)})}).addTo(currentMap).bindTooltip(escapeHtml(p.name||'Punto '+(i+1))));if(detail.waypoints.length)currentMap.fitBounds(detail.waypoints.map(p=>[p.latitude,p.longitude]),{padding:[30,30],maxZoom:13});}
  if(route.calculated){try{const geometry=await api(`/routes/${id}/geometry`);if(view===currentView)drawGeometry(geometry,route);}catch(e){toast(e.message);}}
  const publications=await api(`/routes/${id}/publications?size=12&sort=id,desc`);if(view!==currentView)return;
  $('#routePublications').innerHTML=publications.content.length?publications.content.map(post=>postCard(post)).join(''):'<p class="muted">Todavía no hay publicaciones vinculadas.</p>';observeRoutePreviews(main);
  if((publications.page?.totalPages||1)>1)$('#routePublications').insertAdjacentHTML('beforeend',action('route-posts-more','Cargar más',`data-id="${id}" data-page="1"`));
}
function placeType(type) { return t(type==='PUBLIC_POI'?'Punto de interés público':type==='PRIVATE_POI'?'Punto de interés privado':'Punto de paso'); }
async function renderPlaces(view) {
  main.innerHTML=pageHeader('Mis lugares','Tus puntos de paso y los rincones de la comunidad.',action('add-place','Añadir lugar','','primary'))+`<div class="notice">Los nombres de tus puntos de paso solo los ves tú. Los puntos de interés privados también son personales. Los puntos públicos los ve toda la comunidad y no pueden editarse ni borrarse una vez publicados.</div><fieldset class="place-filters"><legend>${t('Filtrar por tipo')}</legend>${placeTypes.map(type=>`<label class="check"><input type="checkbox" name="placeTypeFilter" value="${type}" ${selectedPlaceTypes.has(type)?'checked':''}>${placeType(type)}</label>`).join('')}</fieldset><div id="placesMap" class="detail-map"></div><p class="muted">Pulsa en el mapa para guardar un nuevo lugar.</p><div id="placeItems" class="grid"></div>`;
  initMap('placesMap');currentMap?.on('click',e=>placeEditor(null,e.latlng));
  await Promise.all([loadPlaces(0,view), loadMapPlaces(view)]);
}
function placeTypeQuery(types) {
  if (types.size === placeTypes.length) return '';
  return Array.from(types, type => '&type=' + encodeURIComponent(type)).join('');
}
async function loadPlaces(page,view=currentView) {
  const request=++placesRequest;
  const data = selectedPlaceTypes.size
    ? await api(`/places?page=${page}&size=12&sort=id,desc${placeTypeQuery(selectedPlaceTypes)}`)
    : {content: []};
  if(view!==currentView||request!==placesRequest)return;
  const target=$('#placeItems');if(!target)return;if(!page)target.innerHTML='';
  target.insertAdjacentHTML('beforeend',data.content.length?data.content.map(p=>`<article class="card"><span class="tag">${placeType(p.type)}</span><h3 style="margin-top:12px" data-user-text>${escapeHtml(p.name||'Lugar sin nombre')}</h3><p class="muted break-word" data-user-text>${escapeHtml(p.description||'')}</p><p class="muted small">${p.latitude.toFixed(5)}, ${p.longitude.toFixed(5)}</p><div class="actions">${action('locate-place','Ver en mapa',`data-id="${p.id}"`,'small')}${p.type!=='PUBLIC_POI'?action('edit-place','Editar',`data-id="${p.id}"`,'small ghost'):''}</div></article>`).join(''):empty('No hay lugares que mostrar.', selectedPlaceTypes.size ? 'Prueba con otros tipos de lugar.' : 'Selecciona al menos un tipo de lugar.'));
  addMore(data,target,'places');translate(target);
}
async function placeEditor(id=null,location=null) {
  const place=id?await api(`/places/${id}`):{latitude:location?.lat,longitude:location?.lng,type:'PRIVATE_POI'};
  if(place.type==='PUBLIC_POI')return toast('Los puntos públicos son inmutables');
  openDialog(`<span class="eyebrow">LUGARES QUE MERECEN UNA PARADA</span><h2>${t(id?'Editar lugar':'Añadir lugar')}</h2><form id="placeForm" data-id="${id||''}"><label>Nombre<input name="name" maxlength="255" value="${escapeHtml(place.name||'')}"></label><label>Descripción<textarea name="description" maxlength="1000">${escapeHtml(place.description||'')}</textarea></label><label>Tipo<select name="type">${['PASS_THROUGH','PRIVATE_POI','PUBLIC_POI'].map(type=>`<option value="${type}" ${place.type===type?'selected':''}>${placeType(type)}</option>`).join('')}</select></label><div class="form-grid"><label>Latitud<input name="latitude" type="number" min="-90" max="90" step="any" required value="${place.latitude??''}"></label><label>Longitud<input name="longitude" type="number" min="-180" max="180" step="any" required value="${place.longitude??''}"></label></div><p class="planner-note">Un punto público será visible para todos e inmutable. Un punto privado solo lo verás tú; si lo usas en una ruta pública, su ubicación formará parte del recorrido, pero su nombre seguirá siendo privado.</p><p class="form-error" role="alert"></p><div class="actions"><button class="primary" type="submit">${t('Guardar')}</button>${id?action('delete-place','Eliminar',`data-id="${id}"`,'danger'):''}</div></form>`);
}
async function profileEditor() {
  const profile=await api('/users/me');
  profilePhoto=profile.photo||null;
  openDialog(`<h2>Editar perfil</h2><form id="profileForm"><label>Foto de perfil<input type="file" id="profilePhoto" accept="image/jpeg,image/png,image/webp"><small>JPEG, PNG o WebP · máximo 2 MB</small></label><div id="profilePhotoPreview">${photoUrl(profilePhoto)?`<img class="photo-preview" src="${photoUrl(profilePhoto)}" alt="Vista previa">`:''}</div>${action('remove-profile-photo','Quitar foto','','small ghost')}<label>Nombre<input name="name" required maxlength="120" value="${escapeHtml(profile.name)}"></label><label>Descripción<textarea name="description" maxlength="500" placeholder="Tu forma de entender la carretera">${escapeHtml(profile.description||'')}</textarea></label><p class="muted">Tu usuario es @${escapeHtml(profile.username)}. El correo y la contraseña no se muestran en tu perfil.</p><p class="form-error" role="alert"></p><button class="primary" type="submit">${t('Guardar')}</button></form>`);
}
function renderSettings() {
  main.innerHTML=pageHeader('Ajustes','Haz que Motorhome se sienta tuyo.')+`<div class="settings-grid"><section class="card"><span class="eyebrow">A TU GUSTO</span><h2>Apariencia</h2><div class="setting-row"><div><b>Color de resaltado</b><p>Elige tu compañero de viaje.</p></div><div class="swatches">${Object.entries(colors).map(([name,value])=>`<button class="swatch ${name===(preferences.color||'blue')?'selected':''}" style="--swatch:${value}" data-action="color" data-color="${name}" aria-label="${t(colorNames[name])}" aria-pressed="${name===(preferences.color||'blue')}"></button>`).join('')}</div></div><div class="setting-row"><b>Tema</b><select id="themeSetting" aria-label="Tema"><option value="dark">${t('Oscuro')}</option><option value="light" ${preferences.theme==='light'?'selected':''}>${t('Claro')}</option></select></div><div class="setting-row"><b>Tamaño de texto</b><select id="fontSetting" aria-label="Tamaño de texto">${[['1','Normal'],['1.1','Grande'],['1.2','Más grande']].map(([value,label])=>`<option value="${value}" ${preferences.fontSize===value?'selected':''}>${t(label)}</option>`).join('')}</select></div><div class="setting-row"><b>Idioma</b><select id="languageSetting" aria-label="Idioma"><option value="es">Español</option><option value="gl" ${preferences.language==='gl'?'selected':''}>Galego</option></select></div><p class="planner-note">Estas preferencias se guardan en este navegador.</p></section><section class="card"><span class="eyebrow">TU ESPACIO</span><h2>Cuenta</h2><div class="settings-links">${action('edit-profile','Editar perfil')}${action('password','Cambiar contraseña')}${action('logout','Cerrar sesión','','danger')}<a class="button" href="#lugares">${t('Mis lugares')} ↗</a></div></section><p class="planner-note">Motorhome · Hecho para disfrutar del camino.<br>Los «me gusta» se incorporarán en una próxima versión.</p></div>`;
  translate(main);
}
function savePreferences(){localStorage.setItem('motorhome_preferences',JSON.stringify(preferences));applyPreferences();}
function passwordEditor() {
  openDialog(`<h2>Cambiar contraseña</h2><form id="passwordForm"><label>Contraseña actual<input name="currentPassword" type="password" required autocomplete="current-password"></label><label>Nueva contraseña<input name="newPassword" type="password" minlength="8" maxlength="128" required autocomplete="new-password"></label><label>Repetir contraseña<input name="confirmation" type="password" minlength="8" maxlength="128" required autocomplete="new-password"></label><p class="planner-note">Al cambiar la contraseña se cerrará tu sesión renovable. Tendrás que entrar con la nueva contraseña.</p><p class="form-error" role="alert"></p><button class="primary" type="submit">${t('Guardar')}</button></form>`);
}
async function removeResource(path,question,next) {
  if(!confirm(question))return;
  await api(path,{method:'DELETE'});dialog.close();toast('Eliminado');if(next)navigate(next);else renderPage();
}
async function runAction(button) {
  const name=button.dataset.action,id=Number(button.dataset.id),index=Number(button.dataset.index);
  if(name==='login')loginDialog.showModal();
  else if(name==='auth-mode')setAuthMode(!registrationMode);
  else if(name==='feed-all'||name==='feed-following'){feedFollowing=name==='feed-following';await renderHome(currentView);}
  else if(name==='routes-all'||name==='routes-following'){routesFollowing=name==='routes-following';await renderExplore(currentView);}
  else if(name==='follow'){await api(`/users/${encodeURIComponent(button.dataset.username)}/follow`,{method:button.dataset.following==='true'?'DELETE':'PUT'});await renderPage();}
  else if(name==='remove-profile-photo'){profilePhoto=null;$('#profilePhotoPreview').innerHTML='';$('#profilePhoto').value='';}
  else if(name==='retry')renderPage();
  else if(name==='compose')await compose();
  else if(name==='logout'){if(confirm('¿Cerrar sesión?'))logout();}
  else if(name==='edit-post')await compose(await api(`/publications/${id}`));
  else if(name==='delete-post')await removeResource(`/publications/${id}`,'¿Eliminar la publicación y todos sus comentarios?');
  else if(name==='save-publication'){
    await api(`/users/me/saved-publications/${id}`,{method:'PUT'});
    button.dataset.action='remove-saved-publication';button.innerHTML=icon('bookmark')+t('Quitar de publicaciones guardadas');
    toast('Publicación guardada');
  }
  else if(name==='remove-saved-publication'){
    await api(`/users/me/saved-publications/${id}`,{method:'DELETE'});
    if(profileTab==='saved-publications'&&profileUsername===session?.id)await loadProfile(0);
    else{button.dataset.action='save-publication';button.innerHTML=icon('bookmark')+t('Guardar publicación');}
    toast('Publicación retirada de tus guardadas');
  }
  else if(name==='save-route-bookmark'){
    await api(`/users/me/saved-routes/${id}`,{method:'PUT'});
    button.dataset.action='remove-saved-route';button.innerHTML=icon('bookmark')+t('Quitar de rutas guardadas');
    toast('Ruta añadida a tus rutas guardadas');
  }
  else if(name==='remove-saved-route'){
    await api(`/users/me/saved-routes/${id}`,{method:'DELETE'});
    if(profileTab==='saved-routes'&&profileUsername===session?.id)await loadProfile(0);
    else{button.dataset.action='save-route-bookmark';button.innerHTML=icon('bookmark')+t('Guardar ruta');}
    toast('Ruta retirada de tus rutas guardadas');
  }
  else if(name==='publish-route'){await compose();$('#publicationForm [name=routeId]').value=String(id);}
  else if(name==='remove-photo'){composerPhoto=null;$('#photoPreview').innerHTML='';$('#publicationPhoto').value='';}
  else if(name==='post-slide'){const slides=button.closest('.post-gallery').querySelector('.post-slides');slides.scrollBy({left:Number(button.dataset.step)*slides.clientWidth,behavior:'smooth'});}
  else if(name==='comments')await openComments(id);
  else if(name==='share'){
    const link=`${location.origin}/#publicacion/${id}`;
    if(navigator.share)await navigator.share({title:'Motorhome · Publicación #'+id,url:link});
    else{await navigator.clipboard.writeText(link);toast('Enlace copiado');}
  }
  else if(name==='delete-comment'){if(confirm('¿Eliminar este comentario?')){await api(`/comments/${id}`,{method:'DELETE'});await loadComments(0);}}
  else if(name==='edit-comment'){
    const comment=await api(`/comments/${id}`);
    const target=$('[data-comments="'+comment.publicationId+'"]');if(!target)return;
    target.querySelector('form').outerHTML=`<form id="editCommentForm" data-id="${id}" data-publication="${comment.publicationId}"><label>Texto<textarea name="content" maxlength="2000" required>${escapeHtml(comment.content)}</textarea></label><p class="form-error" role="alert"></p><button class="primary" type="submit">Guardar</button>${action('cancel-comment','Cancelar',`data-id="${comment.publicationId}"`)}</form>`;
  }
  else if(name==='cancel-comment')await openComments(id,true);
  else if(name==='close-dialog')dialog.close();
  else if(name==='remove-bike-photo'){bikePhoto=null;$('#bikePhotoPreview').innerHTML='';$('#bikePhoto').value='';}
  else if(name==='add-bike')await bikeEditor();
  else if(name==='edit-bike')await bikeEditor(id);
  else if(name==='delete-bike')await removeResource(`/motorbikes/${id}`,'¿Eliminar esta moto?','#perfil/'+encodeURIComponent(session.id)+'/motorbikes');
  else if(name==='edit-profile')await profileEditor();
  else if(name==='password')passwordEditor();
  else if(name==='color'){preferences.color=button.dataset.color;savePreferences();renderSettings();}
  else if(name==='toggle-panel'){$('#plannerPanel').classList.toggle('collapsed');setTimeout(()=>currentMap?.invalidateSize(),50);}
  else if(name==='new-draft'){
    if(routeDirty&&!confirm('¿Descartar los cambios sin guardar?'))return;
    sessionStorage.removeItem(draftKey());routeDraft=newDraft();navigate('#crear');
  }
  else if(name==='move-point'){
    if(editorBusy)return;const next=index+Number(button.dataset.step);if(next<0||next>=routeDraft.waypoints.length)return;
    [routeDraft.waypoints[index],routeDraft.waypoints[next]]=[routeDraft.waypoints[next],routeDraft.waypoints[index]];selectedPoint=next;markDirty();drawWaypoints();renderWaypoints();
  }
  else if(name==='remove-point')removePoint(index);
  else if(name==='address-point'){const address=addressResults[index];if(address){addPoint({lat:address.latitude,lng:address.longitude,name:address.name.slice(0,255),type:'PASS_THROUGH'});currentMap?.setView([address.latitude,address.longitude],13);$('#addressResults').innerHTML='';}}
  else if(name==='generate-loop')generateLoop();
  else if(name==='preview-route')await previewRoute();
  else if(name==='save-route')await saveRoute(false);
  else if(name==='calculate-route')await saveRoute(true);
  else if(name==='recalculate'){await api(`/routes/${id}/calculate`,{method:'POST'});toast('Ruta calculada');await renderRoute(id,currentView);}
  else if(name==='delete-route')await removeResource(`/routes/${id}`,'¿Eliminar la ruta? Sus publicaciones se conservarán sin el enlace.','#perfil/'+encodeURIComponent(session.id)+'/routes');
  else if(name==='add-place')await placeEditor();
  else if(name==='save-map-place'){const point=routeDraft.waypoints.at(-1);if(!point)return toast('Selecciona antes un punto en el mapa');await placeEditor(null,{lat:point.lat,lng:point.lng});}
  else if(name==='edit-place')await placeEditor(id);
  else if(name==='delete-place')await removeResource(`/places/${id}`,'¿Eliminar este lugar? No se podrá borrar si sigue vinculado a una ruta.');
  else if(name==='locate-place'){
    const place=await api(`/places/${id}`);
    const layerCheckbox=$(place.type==='PUBLIC_POI'?'#showPublic':'#showOwn');
    if(layerCheckbox)layerCheckbox.checked=true;
    if(!currentPlaces.some(item=>item.id===id))currentPlaces.push(place);
    drawMapPlaces();
    currentMap?.setView([place.latitude,place.longitude],15);
    poiLayer?.eachLayer(marker=>{if(marker.options.placeId===id)marker.openPopup();});
    $('#placesMap')?.scrollIntoView({behavior:'smooth'});
  }
  else if(name==='route-posts-more'){
    const page=Number(button.dataset.page),data=await api(`/routes/${id}/publications?size=12&page=${page}&sort=id,desc`);
    button.insertAdjacentHTML('beforebegin',data.content.map(post=>postCard(post)).join(''));observeRoutePreviews(main);if(page+1<(data.page?.totalPages||1))button.dataset.page=String(page+1);else button.remove();
  }
  else if(name==='more'){
    const page=Number(button.dataset.page),kind=button.dataset.kind;
    if(kind==='feed')await loadFeed(page);else if(kind==='routes')await loadRoutes(page);
    else if(kind==='people')await loadPeople(page,$('#peopleItems').dataset.query);
    else if(kind==='connections')await loadConnections(page);
    else if(kind==='profile')await loadProfile(page);else if(kind==='comments')await loadComments(page);else if(kind==='places')await loadPlaces(page);
  }
}
document.addEventListener('keydown',event=>{
  if(event.key!=='Delete'&&event.key!=='Backspace')return;
  if(event.target.closest('input,textarea,select,[contenteditable="true"]')||dialog.open||loginDialog.open||!$('#plannerPanel'))return;
  if(selectedPoint!==null){event.preventDefault();removePoint(selectedPoint);}
});
document.addEventListener('click',event=>{
  const row=event.target.closest('[data-select-point]');if(row)selectPoint(Number(row.dataset.selectPoint));
});
document.addEventListener('click',async event=>{
  if(event.target.closest('.skip-link')){event.preventDefault();main.focus();return;}
  const closer=event.target.closest('[data-close]');if(closer){closer.closest('dialog').close();return;}
  const button=event.target.closest('[data-action]');if(!button)return;
  if(button.disabled)return;
  button.disabled=true;try{await runAction(button);}catch(e){if(e.name!=='AbortError')toast(e.message);}finally{if(button.isConnected)button.disabled=false;}
});
$('#sidebarUser').addEventListener('click',()=>{if(!isAuthenticated())loginDialog.showModal();else location.hash='#perfil';});
document.addEventListener('submit',event=>{
  const form=event.target;if(!(form instanceof HTMLFormElement))return;event.preventDefault();
  busy(form,async()=>{
    const data=new FormData(form),value=Object.fromEntries(data);
    if(form.id==='loginForm'){
      if(registrationMode){await api('/auth/register',{method:'POST',body:JSON.stringify(value)});setAuthMode(false);toast('Cuenta creada.');}
      const result=await api('/auth/login',{method:'POST',body:JSON.stringify({email:value.email,password:value.password})});storeSession(result);loginDialog.close();form.reset();updateUser();renderPage();
    }else if(form.id==='routeSearch'){searchQuery=value.q.trim();await loadRoutes(0);}
    else if(form.id==='peopleSearch')await loadPeople(0,value.q.trim());
    else if(form.id==='publicationForm'){
      const payload={title:value.title,content:value.content,routeId:value.routeId?Number(value.routeId):null,photo:composerPhoto,motorbikeId:value.motorbikeId?Number(value.motorbikeId):null};
      await api(composerExisting?`/publications/${composerExisting.id}`:'/publications',{method:composerExisting?'PUT':'POST',body:JSON.stringify(payload)});
      dialog.close();toast(composerExisting?'Publicación actualizada':'Publicación creada');navigate('#inicio');
    }else if(form.id==='commentForm'){
      await api('/comments',{method:'POST',body:JSON.stringify({publicationId:Number(form.dataset.publication),content:value.content})});form.reset();await loadComments(0);
    }else if(form.id==='editCommentForm'){
      await api(`/comments/${form.dataset.id}`,{method:'PUT',body:JSON.stringify({publicationId:Number(form.dataset.publication),content:value.content})});await openComments(Number(form.dataset.publication),true);
    }else if(form.id==='bikeForm'){
      await api(form.dataset.id?`/motorbikes/${form.dataset.id}`:'/motorbikes',{method:form.dataset.id?'PUT':'POST',body:JSON.stringify({...value,year:Number(value.year),photo:bikePhoto,
        displacementCc:optionalNumber(value.displacementCc),powerCv:optionalNumber(value.powerCv),weightKg:optionalNumber(value.weightKg),category:value.category?.trim()||null,description:value.description?.trim()||null})});dialog.close();toast('Moto guardada');renderPage();
    }else if(form.id==='profileForm'){
      const profile=await api('/users/me',{method:'PUT',body:JSON.stringify({name:value.name,description:value.description})});await api('/users/me/photo',{method:'PUT',body:JSON.stringify({photo:profilePhoto})});session.name=profile.name;localStorage.setItem(userKey,JSON.stringify(session));updateUser();dialog.close();renderPage();
    }else if(form.id==='passwordForm'){
      if(value.newPassword!==value.confirmation)throw new Error('Las contraseñas no coinciden');
      await api('/users/me/password',{method:'PUT',body:JSON.stringify({currentPassword:value.currentPassword,newPassword:value.newPassword})});dialog.close();logout(false);toast('Contraseña cambiada. Inicia sesión con la nueva contraseña.');if(!loginDialog.open)loginDialog.showModal();
    }else if(form.id==='addressSearch'){
      addressResults=await api(`/addresses?q=${encodeURIComponent(value.q)}`);
      $('#addressResults').innerHTML=addressResults.length?addressResults.map((a,i)=>`<button class="search-result" type="button" data-action="address-point" data-index="${i}">${icon('pin')}${escapeHtml(a.name)}</button>`).join(''):'<p class="planner-note">No se encontraron direcciones.</p>';
    }else if(form.id==='placeForm'){
      const type=form.querySelector('[name=type]').value;
      if(type==='PUBLIC_POI'&&!confirm('Este lugar será público y no podrá editarse ni borrarse. ¿Publicarlo?'))return;
      await api(form.dataset.id?`/places/${form.dataset.id}`:'/places',{method:form.dataset.id?'PUT':'POST',body:JSON.stringify({name:value.name||null,description:value.description||null,type,latitude:Number(value.latitude),longitude:Number(value.longitude)})});dialog.close();toast('Lugar guardado');if($('#plannerPanel'))await loadMapPlaces();else renderPage();
    }
  });
});
document.addEventListener('input',event=>{
  const el=event.target;
  if(el.dataset.pointName!==undefined){const point=routeDraft.waypoints[Number(el.dataset.pointName)];if(point){point.name=el.value;point.labelDirty=true;markDirty(false);}return;}
  if(el.closest('#plannerPanel')&&el.id!=='addressSearch'&&!el.closest('#addressSearch')){
    if($('#'+el.id+'Value'))$('#'+el.id+'Value').textContent=el.value;
    if(Object.keys(defaultOptions).includes(el.id))$('#routePreset').value='custom';
    if(!['showPublic','showOwn','routeMode','targetKm','bearing'].includes(el.id))markDirty(Object.keys(defaultOptions).includes(el.id));
  }
});
document.addEventListener('change',async event=>{
  const el=event.target;
  if(el.name==='placeTypeFilter'){
    selectedPlaceTypes = new Set(Array.from(document.querySelectorAll('[name="placeTypeFilter"]:checked'), input => input.value));
    drawMapPlaces();
    try { await Promise.all([loadPlaces(0), loadMapPlaces()]); } catch(e) { toast(e.message); }
  }else if(el.id==='profilePhoto'){
    const submit=el.closest('form').querySelector('[type=submit]');submit.disabled=true;
    try{const photo=await readPhoto(el.files[0]);if(photo!==undefined){profilePhoto=photo;$('#profilePhotoPreview').innerHTML=photoUrl(photo)?`<img class="photo-preview" src="${photoUrl(photo)}" alt="Vista previa">`:'';}}catch(e){el.value='';toast(e.message);}finally{submit.disabled=false;}
  }else if(el.id==='publicationPhoto'||el.id==='bikePhoto'){
    const isBike=el.id==='bikePhoto', publish=el.closest('form').querySelector('[type=submit]');
    if(publish)publish.disabled=true;
    try{
      const photo=await readPhoto(el.files[0]);
      if(photo!==undefined){
        if(isBike)bikePhoto=photo;else composerPhoto=photo;
        $(isBike?'#bikePhotoPreview':'#photoPreview').innerHTML=photoUrl(photo)?`<img class="photo-preview" src="${photoUrl(photo)}" alt="Vista previa">`:'';
      }
    }catch(e){el.value='';toast(e.message);}finally{if(publish)publish.disabled=false;}
  }else if(['themeSetting','fontSetting','languageSetting'].includes(el.id)){
    const key={themeSetting:'theme',fontSetting:'fontSize',languageSetting:'language'}[el.id];preferences[key]=el.value;savePreferences();
    if(key==='language')location.reload();else renderSettings();
  }else if(el.id==='showPublic'||el.id==='showOwn')drawMapPlaces();
  else if(el.id==='routeMode'){routeDraft.mode=el.value;$('#circularOptions').open=el.value==='circular';markDirty();}
  else if(el.id==='targetKm'||el.id==='bearing'){routeDraft.targetKm=Number($('#targetKm').value);routeDraft.bearing=Number($('#bearing').value);persistDraft();}
  else if(el.id==='routePreset'){
    const presets={escape:defaultOptions,direct:{...defaultOptions,useHighways:.8,useTolls:.5,useCurvature:.5,useLivingStreets:.1,topSpeed:130},adventure:{...defaultOptions,useTrails:.5,useTracks:.5,useCurvature:.7,topSpeed:70}};
    const preset=presets[el.value];if(preset){for(const [key,value]of Object.entries(preset)){$('#'+key).value=value;if($('#'+key+'Value'))$('#'+key+'Value').textContent=value;}markDirty();}
  }else if(el.dataset.stop!==undefined){const point=routeDraft.waypoints[Number(el.dataset.stop)];point.stop=el.checked;point.placeId=null;point.type=point.stop?'PRIVATE_POI':'PASS_THROUGH';markDirty();}
});
window.addEventListener('hashchange',()=>{
  if(editorBusy){history.replaceState(null,'',previousHash||'#crear');toast('Espera a que termine el guardado');return;}
  previousHash=location.hash;if(dialog.open)dialog.close();collectDraft();renderPage();
});
window.addEventListener('beforeunload',event=>{if(editorBusy){event.preventDefault();event.returnValue='';}});
applyPreferences();
document.querySelectorAll('[data-icon]').forEach(el=>el.insertAdjacentHTML('afterbegin',icon(el.dataset.icon)));
translate(document);updateUser();renderPage();
