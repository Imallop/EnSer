const {test}=require('node:test');
const assert=require('node:assert/strict');
const vm=require('node:vm');
const fs=require('node:fs');
const path=require('node:path');
const code=fs.readFileSync(path.join(__dirname,'../../main/resources/static/js/app.js'),'utf8');
const definitions=code.slice(0,code.indexOf("document.addEventListener('click'"));
function app(){
  const elements=new Map();
  const make=()=>({value:'',checked:true,innerHTML:'',textContent:'',disabled:false,hidden:false,
    classList:{add(){},remove(){}},querySelectorAll:()=>[],append(){},insertAdjacentHTML(){}});
  for(const key of ['routeName','routeDescription','routePrivate','routeStatus','savedRouteLink','plannerPanel','waypointList','pointCount','mapSummary','targetKm','bearing'])elements.set('#'+key,make());
  elements.get('#routeName').value='Mi escapada';elements.get('#routePrivate').value='false';
  elements.get('#targetKm').value=120;elements.get('#bearing').value=90;
  const storage=new Map([['rutalibre_user','{"id":"ana","name":"Ana"}']]);
  const localStorage={getItem:k=>storage.get(k)??null,setItem:(k,v)=>storage.set(k,v),removeItem:k=>storage.delete(k)};
  const context=vm.createContext({document:{querySelector:s=>elements.get(s)||null,createElement:()=>make()},
    localStorage,sessionStorage:localStorage,console,URL,FormData:class{},navigator:{},
    setTimeout:()=>{},confirm:()=>true,window:{},location:{hash:''},L:null});
  vm.runInContext(fs.readFileSync(path.join(__dirname,'../../main/resources/static/js/translations.js'),'utf8'),context);
  vm.runInContext(definitions,context);
  context.toast=()=>{};
  vm.runInContext('routeDraft=newDraft()',context);
  return {context,elements,run:expr=>vm.runInContext(expr,context)};
}
test('una publicación escapa texto ajeno y bloquea fotos con formatos activos',()=>{
  const a=app();const html=a.context.postCard({id:1,authorUsername:'ana',title:'<script>alert(1)</script>',content:'<img onerror=alert(1)>',photo:'data:image/svg+xml,bad',createdAt:'2026-01-01'});
  assert.ok(html.includes('&lt;script&gt;'));assert.ok(!html.includes('<script>'));assert.ok(!html.includes('post-photo'));
  assert.ok(a.context.photoUrl('/9j/AAAA').startsWith('data:image/jpeg;base64,'));
});
test('la propuesta circular mantiene exactamente la salida como destino',()=>{
  const a=app();a.run("routeDraft.waypoints=[{lat:42.8,lng:-8.5,name:'Origen',type:'PASS_THROUGH'}]");
  a.context.generateLoop();
  assert.equal(a.run('routeDraft.waypoints.length'),4);
  assert.equal(a.run('routeDraft.waypoints[0].lat===routeDraft.waypoints[3].lat'),true);
  assert.equal(a.run('routeDraft.waypoints[0].lng===routeDraft.waypoints[3].lng'),true);
  assert.ok(a.run('routeDraft.waypoints.every(p=>Number.isFinite(p.lat)&&Number.isFinite(p.lng))'));
});
test('un fallo de cálculo conserva el id y reintentar no crea otra ruta',async()=>{
  const a=app(),calls=[];a.run("routeDraft.waypoints=[{lat:42,lng:-8,placeId:5},{lat:43,lng:-7,placeId:6}]");
  a.context.api=async(url,options)=>{calls.push([url,options.method]);if(url.endsWith('/calculate'))throw new Error('Valhalla desconectado');return {id:77};};
  await a.context.saveRoute(true);await a.context.saveRoute(true);
  assert.equal(calls.filter(([url,method])=>url==='/routes'&&method==='POST').length,1);
  assert.equal(calls.filter(([url,method])=>url==='/routes/77'&&method==='PUT').length,1);
  assert.equal(a.run('routeDraft.routeId'),77);assert.equal(a.run('editorBusy'),false);
});
test('las opciones enviadas corresponden a las preferencias del usuario',async()=>{
  const a=app();a.run("routeDraft.waypoints=[{lat:42,lng:-8,placeId:5},{lat:43,lng:-7,placeId:6}];routeDraft.options.useCurvature=1;routeDraft.options.topSpeed=70");
  let payload;
  a.context.api=async(url,options)=>{if(url==='/routes')payload=JSON.parse(options.body);return {id:8};};
  await a.context.saveRoute(false);
  assert.equal(payload.useCurvature,1);assert.equal(payload.topSpeed,70);assert.equal(payload.useHighways,0);
});

test('el garaje muestra la foto y conserva el icono para motos sin imagen',()=>{
  const a=app();const bike={id:1,ownerUsername:'ana',brand:'Honda',model:'CB500',year:2020};
  assert.ok(a.context.bikeCard({...bike,photo:'/9j/AAAA'}).includes('class="bike-photo"'));
  assert.ok(a.context.bikeCard(bike).includes('class="bike-icon"'));
  assert.ok(!a.context.bikeCard(bike).includes('class="bike-photo"'));
});

test('la moto abre una ficha y distingue datos opcionales de valores reales',()=>{
  const a=app();const card=a.context.bikeCard({id:9,ownerUsername:'ana',brand:'Honda',model:'CB500',year:2020,displacementCc:471,powerCv:47.5});
  assert.ok(card.includes('href="#moto/9"'));assert.ok(card.includes('471 cc'));assert.ok(card.includes('47.5 CV'));
  assert.ok(a.context.specification('Potencia',null,'CV').includes('Sin especificar'));
  assert.ok(!a.context.specification('Categoría','<script>').includes('<script>'));
  assert.equal(a.context.optionalNumber(''),null);assert.equal(a.context.optionalNumber('47.5'),47.5);
});

test('las rutas sin calcular no solicitan miniatura y las calculadas conservan el enlace',()=>{
  const a=app(),route={id:4,name:'Ruta',ownerUsername:'ana',privateRoute:false};
  const pending=a.context.routeCard(route),ready=a.context.routeCard({...route,calculated:true});
  assert.ok(pending.includes('Sin calcular'));assert.ok(!pending.includes('data-route-preview="'));
  assert.ok(ready.includes('data-route-preview="4"'));assert.ok(ready.includes('href="#ruta/4"'));
  assert.ok(ready.includes('https://www.openstreetmap.org/copyright'));
});

test('la miniatura se carga al entrar en pantalla, usa geometría guardada y se libera al salir',async()=>{
  const a=app(),calls=[];let callback,mapOptions,removed=0,fitted=0;
  const status={hidden:false,textContent:''};
  const element={isConnected:true,dataset:{routePreview:'4',previewState:'pending'},parentElement:{querySelector:()=>status}};
  a.context.IntersectionObserver=class {
    constructor(cb){callback=cb;}observe(){}unobserve(){}disconnect(){}
  };
  const map={fitBounds(){fitted++;},remove(){removed++;}};
  a.context.window.L=a.context.L={
    map(el,options){mapOptions=options;return map;},
    tileLayer:()=>({addTo(){}}),geoJSON:()=>({addTo(){return this;},getBounds(){return {};}})
  };
  a.context.api=async url=>{calls.push(url);return {type:'LineString',coordinates:[[-8,42],[-7,43]]};};
  a.context.observeRoutePreviews({querySelectorAll:()=>[element]});
  assert.equal(calls.length,0);
  callback([{isIntersecting:false,target:element}]);assert.equal(calls.length,0);
  callback([{isIntersecting:true,target:element}]);
  await new Promise(resolve=>setImmediate(resolve));
  assert.deepEqual(calls,['/routes/4/geometry']);assert.equal(fitted,1);
  assert.equal(mapOptions.dragging,false);assert.equal(mapOptions.scrollWheelZoom,false);
  assert.equal(status.hidden,true);assert.equal(element.dataset.previewState,'ready');
  a.context.clearRoutePreviews();assert.equal(removed,1);
});

test('un fallo de geometría deja un aviso sin impedir abrir la ruta',async()=>{
  const a=app(),status={textContent:''};a.context.window.L={};
  a.context.api=async()=>{throw new Error('Temporalmente no disponible');};
  const element={isConnected:true,dataset:{routePreview:'4',previewState:'pending'},parentElement:{querySelector:()=>status}};
  await a.context.loadRoutePreview(element);
  assert.equal(element.dataset.previewState,'error');assert.equal(status.textContent,'Vista previa no disponible');
});

test('Ver en mapa activa la capa oculta y abre el lugar aunque no estuviera cargado',async()=>{
  const a=app();let opened=0,center;
  const place={id:99,type:'PRIVATE_POI',latitude:42.8,longitude:-8.5};
  a.elements.set('#showOwn',{checked:false});a.elements.set('#placesMap',{scrollIntoView(){}});
  a.context.testMap={setView(coords){center=coords;}};
  a.context.testLayer={eachLayer(callback){callback({options:{placeId:99},openPopup(){opened++;}});}};
  a.run('currentMap=testMap;poiLayer=testLayer');
  a.context.drawMapPlaces=()=>{};a.context.api=async()=>place;
  await a.context.runAction({dataset:{action:'locate-place',id:'99'}});
  assert.equal(a.elements.get('#showOwn').checked,true);assert.equal(opened,1);
  assert.equal(center[0],42.8);assert.equal(a.run('currentPlaces[0].id'),99);
});

test('la navegación recarga una sola vez cuando ya estamos en la pantalla de destino',()=>{
  const a=app();let renders=0;a.context.renderPage=()=>{renders++;};
  a.context.location.hash='#inicio';a.context.navigate('#inicio');assert.equal(renders,1);
  a.context.navigate('#explorar');assert.equal(a.context.location.hash,'#explorar');assert.equal(renders,1);
});
