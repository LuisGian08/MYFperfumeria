const API = window.MYF_API ?? '';

function assetUrl(path) {
  if (!path) return '';

  try {
    const apiUrl = API ? new URL(API) : null;
    const localApi = !apiUrl ||
        apiUrl.hostname === 'localhost' ||
        apiUrl.hostname === '127.0.0.1';
    const base = localApi ? location.origin : apiUrl.origin;
    const url = new URL(path, base);

    if (!localApi &&
        (url.hostname === 'localhost' || url.hostname === '127.0.0.1')) {
      return new URL(`${url.pathname}${url.search}${url.hash}`, apiUrl.origin).href;
    }

    return url.href;
  } catch {
    return path;
  }
}

let token = localStorage.getItem('myf_token');
let userId = Number(localStorage.getItem('myf_user') || 1);

let products = [];
let inventories = [];
let atomizerStocks = [];
let brands = [];
let categories = [];
let orders = [];
let inventorySort = { key: null, direction: 'desc' };
let inventoryFocusProductId = null;
let dashboardDailyRows = null;
let dashboardPurchaseRows = null;
let purchaseItems = [];

const atomizerPurchaseOptions = [
  { tipo: 'FRASCO_5ML', label: 'Atomizador de 5 ml + etiqueta', costo: 2.00 },
  { tipo: 'FRASCO_10ML', label: 'Atomizador de 10 ml + etiqueta', costo: 2.50 }
];

const $ = id => document.getElementById(id);

const money = n => `S/ ${Number(n || 0).toFixed(2)}`;
const escapeHtml = value => String(value ?? '').replace(/[&<>"']/g, char => ({
  '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
}[char]));

const authHeaders = () => ({
  'Content-Type': 'application/json',
  'Authorization': 'Bearer ' + token
});


// ======================================================
// PETICIONES
// ======================================================

async function req(path, opt = {}) {

  const r = await fetch(API + path, {
    ...opt,
    headers: {
      ...authHeaders(),
      ...(opt.headers || {})
    }
  });

  const t = await r.text();

  let d;

  try {
    d = t ? JSON.parse(t) : null;
  } catch {
    d = t;
  }

  if (!r.ok) {
    throw new Error(d?.error || t || `HTTP ${r.status}`);
  }

  return d;
}


// ======================================================
// MENSAJES
// ======================================================

function toast(m) {

  $('toast').textContent = m;
  $('toast').classList.add('show');

  clearTimeout(window._toast);

  window._toast = setTimeout(() => {
    $('toast').classList.remove('show');
  }, 2400);
}


// ======================================================
// LOGIN / PANEL
// ======================================================

function showApp() {

  const loginScreen = $('loginScreen');
  const app = $('app');

  if (token) {

    loginScreen.style.display = 'none';

    app.hidden = false;
    app.style.display = '';
    updateTopbarActions('dashboard');

    loadProducts();
    loadDashboard();

  } else {

    loginScreen.style.display = 'flex';
    loginScreen.style.width = '100%';
    loginScreen.style.minHeight = '100vh';
    loginScreen.style.justifyContent = 'center';
    loginScreen.style.alignItems = 'center';

    app.hidden = true;
    app.style.display = 'none';
  }
}


$('login').onclick = async () => {

  try {

    const r = await fetch(API + '/api/auth/login/admin', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json'
      },
      body: JSON.stringify({
        usuario: $('username').value,
        password: $('password').value
      })
    });

    const responseText = await r.text();
    let d;
    try {
      d = responseText ? JSON.parse(responseText) : null;
    } catch {
      d = null;
    }

    if (!r.ok) {
      if (r.status >= 500 && !d) {
        throw new Error(`Auth no está disponible (HTTP ${r.status}). Revisa docker compose logs auth gateway`);
      }
      throw new Error(d?.error || 'Credenciales incorrectas');
    }

    if (!Array.isArray(d.roles) || !d.roles.includes('ADMIN')) { throw new Error('Esta cuenta no tiene acceso administrativo'); }

    token = d.token;
    userId = d.id;

    localStorage.setItem('myf_token', token);
    localStorage.setItem('myf_user', userId);

    $('loginMsg').textContent = '';

    showApp();

  } catch (e) {

    $('loginMsg').textContent = e.message;
  }
};


$('logout').onclick = () => {

  token = null;

  localStorage.removeItem('myf_token');
  localStorage.removeItem('myf_user');

  showApp();
};

$('adminPasswordForm').onsubmit = async event => {
  event.preventDefault();
  $('adminPasswordMsg').textContent = '';

  if ($('adminNewPassword').value !== $('adminConfirmPassword').value) {
    $('adminPasswordMsg').textContent = 'La nueva contraseña y su confirmación no coinciden.';
    return;
  }

  try {
    const result = await req('/api/auth/admin/contrasena', {
      method: 'PUT',
      body: JSON.stringify({
        passwordActual: $('adminCurrentPassword').value,
        passwordNueva: $('adminNewPassword').value,
        confirmarPassword: $('adminConfirmPassword').value
      })
    });
    $('adminPasswordForm').reset();
    $('adminPasswordMsg').textContent = result.mensaje;
  } catch (error) {
    $('adminPasswordMsg').textContent = error.message;
  }
};


// ======================================================
// NAVEGACIÓN
// ======================================================

const title = {
  dashboard: 'Dashboard',
  productos: 'Productos',
  inventario: 'Inventario',
  ventas: 'Nueva venta',
  pedidos: 'Pedidos',
  clientes: 'Clientes',
  alertas: 'Alertas',
  reportes: 'Reportes',
  seguridad: 'Seguridad'
};


function switchTab(name) {

  document.querySelectorAll('.tab').forEach(x => x.hidden = true);

  $(name).hidden = false;

  document.querySelectorAll('.sidebar nav button').forEach(x => {
    x.classList.toggle('active', x.dataset.tab === name);
  });

  $('pageTitle').textContent = title[name] || name;
  updateTopbarActions(name);

  if (name === 'productos') loadProducts();
  if (name === 'inventario') return loadInventory();
  if (name === 'ventas') setupSale();
  if (name === 'pedidos') loadOrders();
  if (name === 'clientes') loadClients();
  if (name === 'alertas') loadAlerts();
  if (name === 'reportes') loadReports();
  if (name === 'dashboard') loadDashboard();
}

function updateTopbarActions(name) {
  $('reloadDashboard').hidden = name !== 'dashboard';
  $('inventoryHeaderActions').hidden = name !== 'inventario';
}

async function showInventoryProduct(productId) {
  if (!products.length) await loadProducts();
  const product = products.find(item => Number(item.id) === Number(productId));
  $('inventorySearch').value = product?.nombre || '';
  inventoryFocusProductId = Number(productId);
  $('notificationsPanel').hidden = true;
  $('notificationsButton').setAttribute('aria-expanded', 'false');
  const loaded = await switchTab('inventario');
  if (!loaded) return;
  const row = document.querySelector(`[data-inventory-product="${Number(productId)}"]`);
  row?.scrollIntoView({ behavior: 'smooth', block: 'center' });
}


document.querySelectorAll('[data-tab]').forEach(b => {
  b.onclick = () => switchTab(b.dataset.tab);
});

document.querySelectorAll('[data-tab-jump]').forEach(b => {
  b.onclick = () => switchTab(b.dataset.tabJump);
});
$('dashboardStats').addEventListener('click', event => {
  const card = event.target.closest('[data-tab-jump]');
  if (card) switchTab(card.dataset.tabJump);
});

const notificationsControl = document.querySelector('.notifications-control');
const sidebarStoreLink = document.querySelector('.sidebar-store-link');
if (sidebarStoreLink) {
  const storeShortcut = sidebarStoreLink.cloneNode(true);
  storeShortcut.className = 'topbar-store-link';
  storeShortcut.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 10h18l-1.5-6h-15L3 10Zm2 0v10h14V10M9 20v-6h6v6"/></svg>';
  storeShortcut.setAttribute('aria-label', 'Abrir tienda');
  storeShortcut.setAttribute('title', 'Abrir tienda');
  sidebarStoreLink.remove();
  document.querySelector('.topbar-icon-actions')?.prepend(storeShortcut);
}
$('reloadDashboard').onclick = loadDashboard;
$('notificationsButton').onclick = () => {
  const panel = $('notificationsPanel');
  panel.hidden = !panel.hidden;
  $('notificationsButton').setAttribute('aria-expanded', String(!panel.hidden));
  if (!panel.hidden) loadAlerts();
};
$('reloadNotifications').onclick = loadAlerts;
document.addEventListener('click', event => {
  if (!notificationsControl.contains(event.target)) {
    $('notificationsPanel').hidden = true;
    $('notificationsButton').setAttribute('aria-expanded', 'false');
  }
});


// ======================================================
// PRODUCTOS
// ======================================================

async function loadProducts() {

  try {

    [products, brands, categories] = await Promise.all([
      req('/api/admin/productos'),
      req('/api/marcas'),
      req('/api/categorias')
    ]);

    renderProducts();
    fillProductSelectors();

  } catch (e) {

    console.error('ERROR CARGANDO PRODUCTOS:', e);
    toast('Error cargando productos: ' + e.message);
  }
}


function renderProducts() {

  if (!$('productRows')) return;

  const query = normalizeSearchTerm($('productSearch').value);
  const visibleProducts = products.filter(product =>
    normalizeSearchTerm(product.nombre).includes(query)
  );
  $('productRows').innerHTML = visibleProducts.map(p => {

    const precios = (p.presentaciones || [])
        .map(x => Number(x.precio));

    const desde = precios.length
        ? Math.min(...precios)
        : 0;

    return `
        <tr>

            <td>
                <div class="mini-product">

                    <div class="thumb">
                        ${
        p.imagenUrl
            ? `<img src="${assetUrl(p.imagenUrl)}" alt="${p.nombre}">`
            : 'MYF'
    }
                    </div>

                    <div>
                        <b>${p.nombre}</b><br>
                        <small>${p.codigo} · ${p.estado}</small>
                    </div>

                </div>
            </td>

            <td>${p.marca || '—'}</td>

            <td>${p.genero}</td>

            <td>
                ${(p.presentaciones || []).map(x => `
                    <span class="badge ${x.tipo.startsWith('DECANT_') ? 'decant' : ''}">
                        ${x.tipo.startsWith('DECANT_') ? 'D' : 'B'}
                        ${Number(x.volumenMl)} ml
                    </span>
                `).join('')}
            </td>

            <td>${money(desde)}</td>

            <td><div class="row-actions">
                <button class="row-action-icon" type="button" data-edit="${p.id}" aria-label="Editar ${escapeHtml(p.nombre)}" title="Editar producto">
                    <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"></path><path d="M14 2v6h6M8 13h5M8 17h3M15.5 14.5l4-4 2 2-4 4-3 1z"></path></svg>
                </button>
                <button class="row-action-icon ${p.estado === 'ACTIVO' ? 'deactivate' : 'activate'}" type="button" data-product-state="${p.id}" data-next-state="${p.estado === 'ACTIVO' ? 'INACTIVO' : 'ACTIVO'}" aria-label="${p.estado === 'ACTIVO' ? 'Desactivar' : 'Activar'} ${escapeHtml(p.nombre)}" title="${p.estado === 'ACTIVO' ? 'Desactivar producto' : 'Activar producto'}">
                    <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 2v10M6.2 5.8a8 8 0 1 0 11.6 0"></path></svg>
                </button>
            </div></td>

        </tr>
        `;
  }).join('') || '<tr><td colspan="6">No se encontraron productos con ese nombre.</td></tr>';


  document.querySelectorAll('[data-edit]').forEach(b => {

    b.onclick = () => {
      openProductForm(Number(b.dataset.edit));
    };
  });


  document.querySelectorAll('[data-product-state]').forEach(b => {

    b.onclick = () => {
      changeProductState(Number(b.dataset.productState), b.dataset.nextState);
    };
  });
}

function normalizeSearchTerm(value) {
  return String(value || '')
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .toLocaleLowerCase();
}

$('productSearch').addEventListener('input', renderProducts);


$('newProduct').onclick = () => openProductForm();


// ======================================================
// MARCAS Y CATEGORÍAS
// ======================================================

async function createBrandFromPrompt(selectInModal = false) {

  const nombre = prompt('Nombre de la nueva marca:');

  if (!nombre?.trim()) return;

  const pais = prompt('País de origen (opcional):') || '';

  try {

    const created = await req('/api/marcas', {
      method: 'POST',
      body: JSON.stringify({
        nombre: nombre.trim(),
        paisOrigen: pais.trim() || null,
        estado: 'ACTIVO'
      })
    });

    toast('Marca creada');

    if (selectInModal) {
      const currentCategory = $('pCategory').value;
      brands = await req('/api/marcas');
      fillCatalogSelects();
      $('pBrand').value = created?.id || '';
      $('pCategory').value = currentCategory;
    } else {
      await loadProducts();
    }

  } catch (e) {

    toast(e.message);
  }
}

async function createCategoryFromPrompt(selectInModal = false) {

  const nombre = prompt('Nombre de la nueva categoría:');

  if (!nombre?.trim()) return;

  const descripcion = prompt('Descripción (opcional):') || '';

  try {

    const created = await req('/api/categorias', {
      method: 'POST',
      body: JSON.stringify({
        nombre: nombre.trim(),
        descripcion: descripcion.trim() || null,
        estado: 'ACTIVO'
      })
    });

    toast('Categoría creada');

    if (selectInModal) {
      const currentBrand = $('pBrand').value;
      categories = await req('/api/categorias');
      fillCatalogSelects();
      $('pCategory').value = created?.id || '';
      $('pBrand').value = currentBrand;
    } else {
      await loadProducts();
    }

  } catch (e) {

    toast(e.message);
  }
}

$('newBrand').onclick = () => createBrandFromPrompt(false);
$('newCategory').onclick = () => createCategoryFromPrompt(false);
$('inlineNewBrand').onclick = () => createBrandFromPrompt(true);
$('inlineNewCategory').onclick = () => createCategoryFromPrompt(true);


// ======================================================
// MODAL PRODUCTO
// ======================================================

$('closeProductModal').onclick = () => {
  $('productModal').classList.remove('open');
};


// ======================================================
// SUBIR IMAGEN DEL PRODUCTO
// ======================================================

$('pImageFile').onchange = async function () {

  const archivo = this.files[0];

  if (!archivo) return;


  // Vista previa inmediata

  const preview = $('pImagePreview');
  const previewBox = $('pImagePreviewBox');

  preview.src = URL.createObjectURL(archivo);
  previewBox.style.display = 'block';


  // Preparar archivo

  const formData = new FormData();

  formData.append('imagen', archivo);


  try {

    const respuesta = await fetch(
        API + '/api/productos/imagen',
        {
          method: 'POST',

          headers: {
            'Authorization': 'Bearer ' + token
          },

          body: formData
        }
    );


    let datos;

    try {
      datos = await respuesta.json();
    } catch {
      datos = {};
    }


    if (!respuesta.ok) {

      throw new Error(
          datos.error ||
          'No se pudo subir la imagen'
      );
    }


    // Guardamos URL de la imagen

    $('pImage').value = datos.url;


    toast('Imagen subida correctamente');


  } catch (e) {

    $('pImage').value = '';

    toast(
        'Error al subir imagen: ' +
        e.message
    );
  }
};


// ======================================================
// SELECTORES MARCA / CATEGORÍA
// ======================================================

function fillCatalogSelects() {

  $('pBrand').innerHTML =
      '<option value="">Sin marca</option>' +
      brands.map(x =>
          `<option value="${x.id}">
                ${x.nombre}
            </option>`
      ).join('');


  $('pCategory').innerHTML =
      '<option value="">Sin categoría</option>' +
      categories.map(x =>
          `<option value="${x.id}">
                ${x.nombre}
            </option>`
      ).join('');
}


// ======================================================
// ABRIR FORMULARIO PRODUCTO
// ======================================================

function openProductForm(id) {

  fillCatalogSelects();

  $('productForm').reset();

  $('productId').value = '';
  $('pImage').value = '';
  $('pBottleCost').disabled = false;
  $('pBottleCost').required = true;
  $('pBottleCost').value = '';
  $('pBottleCostHelp').textContent = 'Este costo queda bloqueado después de registrarlo.';

  $('vBottleMl').value = 100;

  $('productFormMsg').textContent = '';

  $('productFormTitle').textContent =
      id
          ? 'Editar perfume'
          : 'Nuevo perfume';


  // Limpiar vista previa

  $('pImagePreview').src = '';

  $('pImagePreviewBox').style.display =
      'none';


  // EDITAR PRODUCTO

  if (id) {

    const p = products.find(
        x => Number(x.id) === Number(id)
    );

    if (!p) return;


    $('productId').value = p.id;

    $('pCode').value =
        p.codigo || '';

    $('pName').value =
        p.nombre || '';

    $('pBrand').value =
        p.marcaId || '';

    $('pCategory').value =
        p.categoriaId || '';

    $('pGender').value =
        p.genero || 'UNISEX';

    $('pImage').value =
        p.imagenUrl || '';
    $('pBottleCost').value = p.costoBotella ?? '';
    $('pBottleCost').disabled = p.costoBotella != null;
    $('pBottleCostHelp').textContent = p.costoBotella == null
        ? 'Completa el costo pendiente una sola vez; luego quedará bloqueado.'
        : 'Costo registrado y bloqueado.';

    $('pDescription').value =
        p.descripcion || '';
    $('pNotesTop').value = p.notasSalida || '';
    $('pNotesHeart').value = p.notasCorazon || '';
    $('pNotesBase').value = p.notasFondo || '';


    // Mostrar imagen existente

    if (p.imagenUrl) {

      $('pImagePreview').src =
          assetUrl(p.imagenUrl);

      $('pImagePreviewBox').style.display =
          'block';
    }


    const bottle = (p.presentaciones || []).find(x => x.tipo === 'BOTELLA');
    const d10 = (p.presentaciones || []).find(x => x.tipo === 'DECANT_10ML');
    const d5 = (p.presentaciones || []).find(x => x.tipo === 'DECANT_5ML');
    if (bottle) { $('vBottleMl').value = Number(bottle.volumenMl); $('vBottlePrice').value = Number(bottle.precio); }
    if (d10) $('v10Price').value = Number(d10.precio);
    if (d5) $('v5Price').value = Number(d5.precio);
  }


  $('productModal').classList.add('open');
}


// ======================================================
// GUARDAR PRODUCTO
// ======================================================

$('productForm').onsubmit = async e => {

  e.preventDefault();


  const prs = [
    {tipo:'BOTELLA', volumenMl:Number($('vBottleMl').value), precio:Number($('vBottlePrice').value)},
    {tipo:'DECANT_10ML', volumenMl:10, precio:Number($('v10Price').value)},
    {tipo:'DECANT_5ML', volumenMl:5, precio:Number($('v5Price').value)}
  ];


  const body = {

    categoriaId:
        Number(
            $('pCategory').value
        ) || null,

    marcaId:
        Number(
            $('pBrand').value
        ) || null,

    codigo:
        $('pCode').value.trim(),

    nombre:
        $('pName').value.trim(),

    descripcion:
        $('pDescription').value.trim(),
    notasSalida: $('pNotesTop').value.trim(),
    notasCorazon: $('pNotesHeart').value.trim(),
    notasFondo: $('pNotesBase').value.trim(),

    genero:
    $('pGender').value,

    imagenUrl:
        $('pImage').value.trim() || null,

    costoBotella:
        $('pBottleCost').value === '' ? null : Number($('pBottleCost').value),

    presentaciones:
    prs
  };


  try {

    const id =
        $('productId').value;


    await req(
        '/api/productos' +
        (id ? '/' + id : ''),
        {
          method:
              id ? 'PUT' : 'POST',

          body:
              JSON.stringify(body)
        }
    );


    $('productModal')
        .classList
        .remove('open');


    toast('Producto guardado');


    await loadProducts();


  } catch (err) {

    $('productFormMsg').textContent =
        err.message;
  }
};


// ======================================================
// DESACTIVAR PRODUCTO
// ======================================================

async function changeProductState(id, estado) {

  const action = estado === 'ACTIVO' ? 'activar' : 'desactivar';
  if (!confirm(`¿${action} este producto?`)) return;


  try {

    await req(
        '/api/productos/' + id + '/estado',
        {
          method: 'PUT',
          body: JSON.stringify({ estado })
        }
    );

    toast(`Producto ${estado === 'ACTIVO' ? 'activado' : 'desactivado'}`);

    loadProducts();

  } catch (e) {

    toast(e.message);
  }
}


// ======================================================
// INVENTARIO
// ======================================================

async function loadInventory() {

  try {

    [inventories, atomizerStocks] = await Promise.all([
      req('/api/inventario'),
      req('/api/inventario/atomizadores')
    ]);


    if (!products.length) {
      await loadProducts();
    }


    renderInventory();
    renderAtomizerStocks();

  } catch (e) {

    toast(e.message);
    return false;
  }

  return true;
}


function invFor(id) {

  return inventories.find(
      x =>
          Number(x.productoId) ===
          Number(id)
  ) || {

    stockActual: 0,

    stockMinimo: 2,

    stockDecant10: 0,

    stockDecant5: 0,

    stockDecant10Minimo: 2,

    stockDecant5Minimo: 4,

    volumenDecantMl: 0,

    volumenDecantMinimoMl: 20
  };
}


function renderInventory() {

  const query = normalizeSearchTerm($('inventorySearch').value);
  const visibleProducts = products.filter(product =>
    normalizeSearchTerm(product.nombre).includes(query)
  );
  if (inventorySort.key) {
    visibleProducts.sort((first, second) => {
      const firstValue = Number(invFor(first.id)[inventorySort.key] || 0);
      const secondValue = Number(invFor(second.id)[inventorySort.key] || 0);
      const difference = secondValue - firstValue;
      return inventorySort.direction === 'desc' ? difference : -difference;
    });
  }

  $('inventoryGrid').innerHTML =
      visibleProducts.map(p => {

        const x =
            invFor(p.id);

        const bottle =
            (p.presentaciones || [])
                .find(
                    z =>
                        z.tipo ===
                        'BOTELLA'
                );

        const presentations = p.presentaciones || [];
        const hasBottle = Boolean(bottle);
        const decant10 = presentations.find(z => z.tipo === 'DECANT_10ML');
        const decant5 = presentations.find(z => z.tipo === 'DECANT_5ML');
        const bottleStock = Number(x.stockActual || 0);
        const decantMl = Number(x.volumenDecantMl || 0);
        const bottleStatus = stockStatus(bottleStock, Number(x.stockMinimo ?? 2));
        const decant10Stock = Number(x.stockDecant10 || 0);
        const decant5Stock = Number(x.stockDecant5 || 0);
        const decant10Status = stockStatus(decant10Stock, Number(x.stockDecant10Minimo ?? 2));
        const decant5Status = stockStatus(decant5Stock, Number(x.stockDecant5Minimo ?? 4));
        const mlStatus = stockStatus(decantMl, Number(x.volumenDecantMinimoMl ?? 20));

        return `
          <tr class="${Number(p.id) === inventoryFocusProductId ? 'inventory-row-focused' : ''}" data-inventory-product="${p.id}">
            <td>
              <div class="mini-product">
                <div class="thumb">
                  ${p.imagenUrl
                    ? `<img src="${escapeHtml(assetUrl(p.imagenUrl))}" alt="${escapeHtml(p.nombre)}">`
                    : 'MYF'}
                </div>
                <div>
                  <b>${escapeHtml(p.nombre)}</b><br>
                  <small>${escapeHtml(p.marca || 'Sin marca')} · #${p.id}</small>
                </div>
              </div>
            </td>
            <td>${hasBottle
              ? inventoryStockCell(bottleStock, 'und.', bottleStatus)
              : '<span class="inventory-not-available">—</span>'}</td>
            <td>${decant10
              ? inventoryStockCell(decant10Stock, 'unid.', decant10Status)
              : '<span class="inventory-not-available">—</span>'}</td>
            <td>${decant5
              ? inventoryStockCell(decant5Stock, 'unid.', decant5Status)
              : '<span class="inventory-not-available">—</span>'}</td>
            <td>${decant10 || decant5
              ? inventoryStockCell(decantMl, 'ml', mlStatus)
              : '<span class="inventory-not-available">—</span>'}</td>
            <td>
              <button class="inventory-edit-button" type="button" data-update-inventory="${p.id}" aria-label="Editar inventario de ${escapeHtml(p.nombre)}" title="Editar inventario">
                <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"></path><path d="M14 2v6h6M8 13h5M8 17h3M15.5 14.5l4-4 2 2-4 4-3 1z"></path></svg>
              </button>
            </td>
          </tr>
        `;

      }).join('') || '<tr><td colspan="6">No se encontraron productos con ese nombre.</td></tr>';

  document.querySelectorAll('[data-update-inventory]').forEach(button => {
    button.onclick = () => openInventoryModal(Number(button.dataset.updateInventory));
  });
  document.querySelectorAll('[data-inventory-sort]').forEach(button => {
    const active = button.dataset.inventorySort === inventorySort.key;
    button.closest('th').setAttribute(
        'aria-sort',
        active ? (inventorySort.direction === 'desc' ? 'descending' : 'ascending') : 'none'
    );
    button.querySelector('span').textContent = active
        ? (inventorySort.direction === 'desc' ? '▼' : '▲')
        : '↕';
  });
}

function renderAtomizerStocks() {
  const stockByType = new Map((atomizerStocks || []).map(item => [item.tipo, item]));
  $('atomizerStockGrid').innerHTML = atomizerPurchaseOptions.map(option => {
    const stock = stockByType.get(option.tipo);
    const quantity = Number(stock?.cantidad || 0);
    const status = quantity > 0 ? 'ok' : 'out';
    return `<article class="atomizer-stock-card">
      <div><small>${option.tipo === 'FRASCO_5ML' ? 'DECANT 5 ML' : 'DECANT 10 ML'}</small><h4>${escapeHtml(option.label)}</h4></div>
      <strong class="atomizer-quantity ${status}">${quantity}<span> unidades</span></strong>
      <p>Costo atomizador: ${money(Number(stock?.costoUnitario ?? option.costo))} (incluye S/ 0.50 de etiqueta). Se consume al preparar decants.</p>
    </article>`;
  }).join('');
}

$('inventorySearch').addEventListener('input', () => {
  inventoryFocusProductId = null;
  renderInventory();
});

document.querySelectorAll('[data-inventory-sort]').forEach(button => {
  button.onclick = () => {
    const key = button.dataset.inventorySort;
    if (inventorySort.key === key) {
      inventorySort.direction = inventorySort.direction === 'desc' ? 'asc' : 'desc';
    } else {
      inventorySort = { key, direction: 'desc' };
    }
    renderInventory();
  };
});

function stockStatus(value, minimum) {
  if (value <= 0) return 'out';
  return value <= minimum ? 'low' : 'ok';
}

function inventoryStockCell(value, unit, status) {
  const label = status === 'out'
    ? 'Sin stock'
    : status === 'low'
      ? 'Stock mínimo'
      : 'Stock suficiente';
  return `<span class="inventory-stock-cell">
    <strong>${value} ${unit}</strong>
    <span class="stock-light ${status}" role="img" aria-label="${label}" title="${label}"></span>
  </span>`;
}

function ensurePurchaseModal() {
  if ($('purchaseModal')) return;
  document.body.insertAdjacentHTML('beforeend', `
    <div class="modal" id="purchaseModal" aria-hidden="true">
      <div class="modal-card purchase-modal-card">
        <button class="close" id="closePurchaseModal" type="button" aria-label="Cerrar">×</button>
        <small>Ingreso de inventario</small><h2>Registrar pedido</h2>
        <p>La fecha se registra automáticamente. Al guardar, el pedido se recibe y actualiza las existencias.</p>
        <label>Buscar perfume o frasco<input id="purchaseItemSearch" type="search" autocomplete="off" placeholder="Escribe nombre, marca o frasco..."></label>
        <div id="purchaseItemResults" class="purchase-item-results" aria-live="polite"></div>
        <form id="purchaseForm">
          <div class="purchase-lines-heading"><h3>Artículos del pedido</h3><span>Atomizador + etiqueta: S/ 2.00 (5 ml) · S/ 2.50 (10 ml)</span></div>
          <div class="table-wrap"><table class="purchase-lines-table"><thead><tr><th>Artículo</th><th>Cantidad</th><th>Costo unitario</th><th>Subtotal</th><th></th></tr></thead><tbody id="purchaseItems"></tbody></table></div>
          <p id="purchaseEmpty" class="purchase-empty">Busca y agrega perfumes o frascos al pedido.</p>
          <div class="form-grid purchase-form-fields">
            <label>Costo total de envío<input id="purchaseShipping" type="number" min="0" step="0.01" value="0.00" required></label>
            <label>Observación opcional<textarea id="purchaseObservation" rows="2" maxlength="1000"></textarea></label>
          </div>
          <p class="purchase-cost-note">El envío se divide en partes iguales por cada botella completa; no se asigna a los frascos atomizadores. Merma estimada: 5% del rendimiento para calcular el costo de decants.</p>
          <div class="purchase-totals" id="purchaseTotals"></div>
          <p id="purchaseMsg" class="error" role="status"></p>
          <button class="primary full" id="savePurchase" type="submit">Registrar y recibir pedido</button>
        </form>
      </div>
    </div>`);

  $('closePurchaseModal').onclick = closePurchaseModal;
  $('purchaseModal').addEventListener('click', event => {
    if (event.target === $('purchaseModal')) closePurchaseModal();
  });
  $('purchaseItemSearch').addEventListener('input', renderPurchaseSearch);
  $('purchaseShipping').addEventListener('input', renderPurchaseTotals);
  $('purchaseForm').onsubmit = submitPurchaseOrder;
  document.addEventListener('keydown', event => {
    if (event.key === 'Escape' && $('purchaseModal')?.classList.contains('open')) {
      closePurchaseModal();
    }
  });
}

function openPurchaseModal() {
  ensurePurchaseModal();
  purchaseItems = [];
  $('purchaseItemSearch').value = '';
  $('purchaseShipping').value = '0.00';
  $('purchaseObservation').value = '';
  $('purchaseMsg').textContent = '';
  $('purchaseModal').classList.add('open');
  $('purchaseModal').setAttribute('aria-hidden', 'false');
  renderPurchaseSearch();
  renderPurchaseLines();
  $('purchaseItemSearch').focus();
}

function closePurchaseModal() {
  $('purchaseModal').classList.remove('open');
  $('purchaseModal').setAttribute('aria-hidden', 'true');
}

function renderPurchaseSearch() {
  const query = normalizeSearchTerm($('purchaseItemSearch').value);
  if (!query.trim()) {
    $('purchaseItemResults').innerHTML = '<p class="purchase-search-empty">Escribe para buscar perfumes o atomizadores.</p>';
    return;
  }
  const bottleOptions = products.flatMap(product => {
    const bottle = (product.presentaciones || []).find(item => item.tipo === 'BOTELLA');
    if (!bottle) return [];
    const text = `${product.nombre} ${product.marca || ''} ${product.codigo || ''} botella`;
    return normalizeSearchTerm(text).includes(query)
        ? [{ key: `BOTELLA:${product.id}`, label: `${product.nombre} · ${Number(bottle.volumenMl)} ml · ${product.costoBotella == null ? 'costo pendiente' : money(product.costoBotella)}`, type: 'BOTELLA', productId: Number(product.id), presentationId: Number(bottle.id), volumeMl: Number(bottle.volumenMl), productName: product.nombre }]
        : [];
  });
  const atomizerOptions = atomizerPurchaseOptions
      .filter(option => normalizeSearchTerm(option.label).includes(query))
      .map(option => ({
        key: option.tipo,
        label: `${option.label} · ${money(option.costo)}`,
        type: option.tipo
      }));
  const options = [...atomizerOptions, ...bottleOptions].slice(0, 10);
  $('purchaseItemResults').innerHTML = options.map(option =>
    `<button type="button" class="purchase-search-result" data-purchase-add="${escapeHtml(option.key)}">${escapeHtml(option.label)}</button>`
  ).join('') || '<p class="purchase-search-empty">No se encontraron artículos.</p>';
  document.querySelectorAll('[data-purchase-add]').forEach(button => {
    button.onclick = () => addPurchaseItem(button.dataset.purchaseAdd);
  });
}

function addPurchaseItem(key) {
  const [type, identifier] = key.split(':');
  let line;
  if (type === 'BOTELLA') {
    const product = products.find(item => Number(item.id) === Number(identifier));
    const presentation = product?.presentaciones?.find(item => item.tipo === 'BOTELLA');
    if (!product || !presentation) {
      toast('No se encontró la presentación de botella seleccionada');
      return;
    }
    if (product.costoBotella == null || !Number.isFinite(Number(product.costoBotella))) {
      toast(`Completa una sola vez el costo de botella en la ficha de ${product.nombre}`);
      return;
    }
    line = {
      key, tipo: type, productoId: Number(product.id), presentacionId: Number(presentation.id),
      nombreProducto: product.nombre, volumenMl: Number(presentation.volumenMl), cantidad: 1,
      costoUnitario: Number(product.costoBotella)
    };
  } else {
    const option = atomizerPurchaseOptions.find(item => item.tipo === type);
    if (!option) return;
    line = { key: type, tipo: type, nombreProducto: option.label, cantidad: 1, costoUnitario: option.costo };
  }
  const existing = purchaseItems.find(item => item.key === line.key);
  if (existing) existing.cantidad++;
  else purchaseItems.push(line);
  $('purchaseMsg').textContent = '';
  renderPurchaseLines();
}

function renderPurchaseLines() {
  $('purchaseEmpty').hidden = purchaseItems.length > 0;
  $('purchaseItems').innerHTML = purchaseItems.map((item, index) => {
    const subtotal = Number(item.costoUnitario || 0) * item.cantidad;
    return `<tr>
      <td><b>${escapeHtml(item.nombreProducto)}</b>${item.tipo === 'BOTELLA' ? `<small>${item.volumenMl} ml · costo de perfume por botella</small>` : '<small>Etiqueta incluida · costo fijo</small>'}</td>
      <td><input type="number" min="1" step="1" required value="${item.cantidad}" data-purchase-quantity="${index}" aria-label="Cantidad de ${escapeHtml(item.nombreProducto)}"></td>
      <td><strong>${money(item.costoUnitario)}</strong>${item.tipo === 'BOTELLA' ? '<small>Desde la ficha del producto</small>' : '<small>Incluye etiqueta</small>'}</td>
      <td>${money(subtotal)}</td>
      <td><button type="button" class="purchase-remove" data-purchase-remove="${index}" aria-label="Quitar ${escapeHtml(item.nombreProducto)}">×</button></td>
    </tr>`;
  }).join('');
  document.querySelectorAll('[data-purchase-quantity]').forEach(input => {
    input.addEventListener('input', () => {
      purchaseItems[Number(input.dataset.purchaseQuantity)].cantidad = Number(input.value);
      renderPurchaseTotals();
    });
  });
  document.querySelectorAll('[data-purchase-remove]').forEach(button => {
    button.onclick = () => {
      purchaseItems.splice(Number(button.dataset.purchaseRemove), 1);
      renderPurchaseLines();
    };
  });
  renderPurchaseTotals();
}

function purchaseShippingAllocations() {
  const bottleLines = purchaseItems.filter(item => item.tipo === 'BOTELLA');
  const totalBottleCount = bottleLines.reduce((sum, item) => sum + (Number(item.cantidad) || 0), 0);
  const shipping = Math.round((Number($('purchaseShipping')?.value) || 0) * 100);
  const perBottleCents = totalBottleCount ? Math.floor(shipping / totalBottleCount) : 0;
  let remainingCents = totalBottleCount ? shipping % totalBottleCount : 0;
  const allocated = new Map();
  for (const item of bottleLines) {
    const quantity = Number(item.cantidad) || 0;
    const extraUnits = Math.min(remainingCents, quantity);
    allocated.set(item.key, (perBottleCents * quantity + extraUnits) / 100);
    remainingCents -= extraUnits;
  }
  return { totalBottleCount, allocated };
}

function renderPurchaseTotals() {
  if (!$('purchaseTotals')) return;
  const { totalBottleCount, allocated } = purchaseShippingAllocations();
  let subtotal = 0;
  let bottleCost = 0;
  for (const item of purchaseItems) {
    const lineCost = (Number(item.costoUnitario) || 0) * (Number(item.cantidad) || 0) +
        (allocated.get(item.key) || 0);
    subtotal += lineCost;
    if (item.tipo === 'BOTELLA') bottleCost += (Number(item.costoUnitario) || 0) * (Number(item.cantidad) || 0);
  }
  const shipping = Number($('purchaseShipping')?.value) || 0;
  const total = subtotal + shipping - [...allocated.values()].reduce((sum, value) => sum + value, 0);
  const freightPerBottle = totalBottleCount ? shipping / totalBottleCount : 0;
  $('purchaseTotals').innerHTML = `
    <div><span>Botellas completas</span><strong>${totalBottleCount}</strong></div>
    <div><span>Envío total · ${totalBottleCount ? `${money(freightPerBottle)} por botella` : 'sin botellas para distribuir'}</span><strong>${money(shipping)}</strong></div>
    <div><span>Perfumes y frascos</span><strong>${money(bottleCost + purchaseItems.filter(item => item.tipo !== 'BOTELLA').reduce((sum, item) => sum + Number(item.costoUnitario) * Number(item.cantidad || 0), 0))}</strong></div>
    <div class="purchase-grand-total"><span>Total del pedido</span><strong>${money(total)}</strong></div>`;
}

async function submitPurchaseOrder(event) {
  event.preventDefault();
  $('purchaseMsg').textContent = '';
  if (!purchaseItems.length) {
    $('purchaseMsg').textContent = 'Agrega al menos un perfume o frasco al pedido.';
    return;
  }
  const { totalBottleCount } = purchaseShippingAllocations();
  const shipping = Number($('purchaseShipping').value);
  if (!Number.isFinite(shipping) || shipping < 0 || !Number.isInteger(Math.round(shipping * 100))) {
    $('purchaseMsg').textContent = 'Ingresa un costo de envío válido.';
    return;
  }
  if (shipping > 0 && totalBottleCount === 0) {
    $('purchaseMsg').textContent = 'Agrega al menos una botella completa para distribuir el costo de envío.';
    return;
  }
  for (const item of purchaseItems) {
    if (!Number.isInteger(Number(item.cantidad)) || Number(item.cantidad) < 1) {
      $('purchaseMsg').textContent = `La cantidad de ${item.nombreProducto} debe ser un entero positivo.`;
      return;
    }
  }

  const button = $('savePurchase');
  button.disabled = true;
  try {
    const body = {
      costoEnvio: Number(shipping.toFixed(2)),
      observacion: $('purchaseObservation').value.trim() || null,
      items: purchaseItems.map(item => ({
        tipo: item.tipo,
        ...(item.tipo === 'BOTELLA' ? {
          productoId: item.productoId,
          presentacionId: item.presentacionId,
          nombreProducto: item.nombreProducto,
          volumenMl: item.volumenMl
        } : {}),
        cantidad: Number(item.cantidad)
      }))
    };
    const order = await req('/api/inventario/pedidos', {
      method: 'POST',
      body: JSON.stringify(body)
    });
    closePurchaseModal();
    purchaseItems = [];
    await loadInventory();
    if (!$('reportes').hidden) await loadPurchaseReports();
    toast(`Pedido #${order.id} recibido; inventario y costos registrados`);
  } catch (error) {
    $('purchaseMsg').textContent = error.message;
  } finally {
    button.disabled = false;
  }
}

function renderPurchaseReports(purchaseOrders) {
  const rows = purchaseOrders || [];
  const total = rows.reduce((sum, order) => sum + Number(order.totalCosto || 0), 0);
  const shipping = rows.reduce((sum, order) => sum + Number(order.costoEnvio || 0), 0);
  const bottleCount = rows.reduce((sum, order) => sum + (order.items || [])
      .filter(item => item.tipo === 'BOTELLA')
      .reduce((count, item) => count + Number(item.cantidad || 0), 0), 0);
  $('purchaseReportStats').innerHTML = `
    <article class="purchase-report-stat"><small>Pedidos recientes</small><strong>${rows.length}</strong></article>
    <article class="purchase-report-stat"><small>Inversión registrada</small><strong>${money(total)}</strong></article>
    <article class="purchase-report-stat"><small>Envío acumulado</small><strong>${money(shipping)}</strong></article>
    <article class="purchase-report-stat"><small>Botellas completas</small><strong>${bottleCount}</strong></article>`;
  $('purchaseReportRows').innerHTML = rows.map(order => {
    const details = (order.items || []).map(item => {
      const freightPerBottle = item.tipo === 'BOTELLA' && Number(item.cantidad) > 0
          ? Number(item.costoEnvioAsignado) / Number(item.cantidad) : 0;
      const costText = item.tipo === 'BOTELLA'
          ? `${money(item.costoUnitario)} c/u + ${money(freightPerBottle)} envío/botella`
          : `${money(item.costoUnitario)} c/u`;
      const decantCosts = item.costoEstimadoDecant5 == null ? '' :
          `<small>Costo estimado decant 5 ml: ${money(item.costoEstimadoDecant5)} · 10 ml: ${money(item.costoEstimadoDecant10)}</small>`;
      return `<div class="purchase-report-line"><b>${escapeHtml(item.nombreProducto)}</b><span>${Number(item.cantidad)} unid. · ${costText} · subtotal ${money(item.costoTotal)}</span>${decantCosts}</div>`;
    }).join('');
    const date = order.fechaPedido
        ? new Date(order.fechaPedido).toLocaleString('es-PE')
        : 'Fecha no disponible';
    return `<tr><td><b>Pedido #${Number(order.id)}</b><br><small>${escapeHtml(date)}</small>${order.observacion ? `<small>${escapeHtml(order.observacion)}</small>` : ''}</td><td>${details || 'Sin detalle'}</td><td>${money(order.costoEnvio)}</td><td><strong>${money(order.totalCosto)}</strong></td></tr>`;
  }).join('') || '<tr><td colspan="4">No hay pedidos de compra registrados.</td></tr>';
}

async function loadPurchaseReports() {
  try {
    renderPurchaseReports(await req('/api/inventario/pedidos'));
  } catch (error) {
    $('purchaseReportRows').innerHTML = `<tr><td colspan="4">No se pudieron cargar los costos: ${escapeHtml(error.message)}</td></tr>`;
  }
}

$('openPurchaseModal').onclick = openPurchaseModal;
$('reloadPurchaseReports').onclick = loadPurchaseReports;

function openInventoryModal(id) {
  const product = products.find(item => Number(item.id) === Number(id));
  if (!product) {
    toast('No se encontró el producto seleccionado');
    return;
  }

  const inventory = invFor(id);
  const presentations = product.presentaciones || [];
  const bottle = presentations.find(item => item.tipo === 'BOTELLA');
  const decant10 = presentations.find(item => item.tipo === 'DECANT_10ML');
  const decant5 = presentations.find(item => item.tipo === 'DECANT_5ML');
  const hasBottle = Boolean(bottle);
  const hasDecants = Boolean(decant10 || decant5);
  const bottleMl = Number(bottle?.volumenMl || 0);

  $('inventoryModal').querySelector('h2').textContent = 'Gestionar inventario';
  $('inventoryProductId').value = product.id;
  $('inventoryProductInfo').innerHTML = `
    ${product.imagenUrl
      ? `<img src="${escapeHtml(assetUrl(product.imagenUrl))}" alt="">`
      : '<span class="inventory-product-placeholder">MYF</span>'}
    <div><strong>${escapeHtml(product.nombre)}</strong>
      <span>${escapeHtml(product.marca || 'Sin marca')} · ${escapeHtml(product.codigo || `#${product.id}`)}</span>
      <span>Botella: ${hasBottle ? `${bottleMl} ml` : 'No disponible'} · Decants: ${hasDecants ? '5 ml y 10 ml' : 'No disponibles'}</span>
    </div>`;
  $('inventoryBottleStockValue').textContent = hasBottle
      ? `${Number(inventory.stockActual || 0)} unidades`
      : 'No disponible';
  $('inventoryFreeMlValue').textContent = hasDecants
      ? `${Number(inventory.volumenDecantMl || 0)} ml libres`
      : 'No disponible';
  $('inventoryDecant10Stock').textContent = Number(inventory.stockDecant10 || 0);
  $('inventoryDecant5Stock').textContent = Number(inventory.stockDecant5 || 0);
  $('inventoryAssign10').value = '';
  $('inventoryAssign10').disabled = !decant10;
  $('inventoryAssign5').value = '';
  $('inventoryAssign5').disabled = !decant5;
  $('inventoryStandardPanel').hidden = false;
  $('inventoryGeneralPanel').hidden = true;
  $('generalBottleStock').value = Number(inventory.stockActual || 0);
  $('generalBottleStock').disabled = !hasBottle;
  $('generalDecant10Stock').value = Number(inventory.stockDecant10 || 0);
  $('generalDecant10Stock').disabled = !decant10;
  $('generalDecant5Stock').value = Number(inventory.stockDecant5 || 0);
  $('generalDecant5Stock').disabled = !decant5;
  $('generalFreeMl').value = Number(inventory.volumenDecantMl || 0);
  $('generalFreeMl').disabled = !hasDecants;
  $('generalAdjustmentReason').value = '';

  const openBottleButton = $('inventoryOpenBottle');
  openBottleButton.hidden = !hasBottle || !hasDecants || Number(inventory.stockActual || 0) < 1;
  openBottleButton.onclick = () => openBottleForDecants(id, bottleMl);
  $('enableGeneralInventory').onclick = () => setGeneralInventoryMode(true);
  $('cancelGeneralInventory').onclick = () => setGeneralInventoryMode(false);
  $('assignDecant10').onclick = () => assignDecantStock(id, 'DECANT_10ML');
  $('assignDecant5').onclick = () => assignDecantStock(id, 'DECANT_5ML');
  $('inventoryModal').classList.add('open');
  $('inventoryModal').setAttribute('aria-hidden', 'false');
}

function setGeneralInventoryMode(enabled) {
  $('inventoryStandardPanel').hidden = enabled;
  $('inventoryGeneralPanel').hidden = !enabled;
}

function closeInventoryModal() {
  $('inventoryModal').classList.remove('open');
  $('inventoryModal').setAttribute('aria-hidden', 'true');
}

$('closeInventoryModal').onclick = closeInventoryModal;
$('inventoryModal').addEventListener('click', event => {
  if (event.target === $('inventoryModal')) {
    closeInventoryModal();
  }
});
document.addEventListener('keydown', event => {
  if (event.key === 'Escape') {
    closeInventoryModal();
    closeMovementModal();
  }
});

async function assignDecantStock(id, type) {
  const product = products.find(item => Number(item.id) === Number(id));
  const is10Ml = type === 'DECANT_10ML';
  const quantity = Number($(is10Ml ? 'inventoryAssign10' : 'inventoryAssign5').value);
  const assignButton = $(is10Ml ? 'assignDecant10' : 'assignDecant5');
  const presentation = (product?.presentaciones || []).find(item => item.tipo === type);
  if (!Number.isInteger(quantity) || quantity < 1) {
    toast('Ingresa una cantidad entera mayor que cero');
    return;
  }
  if (!presentation) {
    toast('No se encontró la presentación seleccionada');
    return;
  }
  assignButton.disabled = true;
  try {
    await req(`/api/inventario/${id}/decant/stock/entrada`, {
      method: 'POST',
      body: JSON.stringify({
        cantidad: quantity,
        tipoPresentacion: type,
        presentacionId: presentation.id,
        motivo: `Preparación de stock de decants ${is10Ml ? 10 : 5} ml`,
        usuarioId: userId
      })
    });
    closeInventoryModal();
    if (!await loadInventory()) return;
    openInventoryModal(id);
    toast('Stock de decants ingresado; se descontaron los ml libres');
  } catch (e) {
    toast(e.message);
  } finally {
    assignButton.disabled = false;
  }
}

$('inventoryGeneralForm').onsubmit = async event => {
  event.preventDefault();
  const id = Number($('inventoryProductId').value);
  await saveGeneralInventory(id);
};

// ======================================================
// ABRIR BOTELLA PARA DECANTS
// ======================================================

async function openBottleForDecants(
    id,
    ml
) {

  if (!confirm(
      `¿Abrir una botella cerrada y agregar ${ml} ml al inventario de decants?`
  )) return;


  try {

    await req(
        `/api/inventario/${id}/decant/abrir`,
        {
          method: 'POST',

          body: JSON.stringify({

            mililitros: ml,

            motivo:
                'Botella abierta para preparar decants',

            usuarioId:
            userId
          })
        }
    );


    toast(
        'Botella abierta para decants'
    );


    closeInventoryModal();
    await loadInventory();


  } catch (e) {

    toast(e.message);
  }
}


async function saveGeneralInventory(id) {
  const product = products.find(item => Number(item.id) === Number(id));
  if (!product) {
    toast('No se encontró el producto seleccionado');
    return;
  }
  const presentations = product.presentaciones || [];
  const reason = $('generalAdjustmentReason').value.trim();
  if (!reason) {
    toast('El motivo del ajuste general es obligatorio');
    return;
  }
  try {
    await req(`/api/inventario/${id}/general/ajustar`, {
      method: 'POST',
      body: JSON.stringify({
        stockActual: Number($('generalBottleStock').value),
        stockDecant10: Number($('generalDecant10Stock').value),
        stockDecant5: Number($('generalDecant5Stock').value),
        volumenDecantMl: Number($('generalFreeMl').value),
        presentacionBotellaId: presentations.find(item => item.tipo === 'BOTELLA')?.id ?? null,
        presentacionDecant10Id: presentations.find(item => item.tipo === 'DECANT_10ML')?.id ?? null,
        presentacionDecant5Id: presentations.find(item => item.tipo === 'DECANT_5ML')?.id ?? null,
        usuarioId: userId,
        motivo: reason
      })
    });
    closeInventoryModal();
    if (!await loadInventory()) return;
    toast('Ajuste general guardado; movimientos registrados');
  } catch (e) {
    toast(e.message);
  }
}

// ======================================================
// MOVIMIENTOS INVENTARIO
// ======================================================

function renderMovements(inventoryMovements, atomizerMovements) {
  const entries = [
    ...(inventoryMovements || []).map(item => {
      const product = products.find(value => Number(value.id) === Number(item.productoId));
      return {
        fecha: item.fechaMovimiento,
        producto: product ? `${product.nombre} (#${item.productoId})` : `Producto #${item.productoId}`,
        movimiento: item.tipoMovimiento,
        cantidad: `${item.cantidad} ${item.unidad === 'ML' ? 'ml' : 'u.'}`,
        costo: item.costoUnitario == null ? '—' : money(item.costoUnitario),
        referencia: item.referenciaVentaId || '—',
        motivo: item.motivo || ''
      };
    }),
    ...(atomizerMovements || []).map(item => ({
      fecha: item.fechaMovimiento,
      producto: item.tipo === 'FRASCO_5ML' ? 'Atomizador 5 ml' : 'Atomizador 10 ml',
      movimiento: item.tipoMovimiento,
      cantidad: `${item.cantidad} u.`,
      costo: money(item.costoUnitario),
      referencia: item.pedidoCompraId ? `Pedido #${item.pedidoCompraId}` : '—',
      motivo: item.motivo || ''
    }))
  ].sort((first, second) => new Date(second.fecha) - new Date(first.fecha));

  $('movementRows').innerHTML = entries.map(item => `
    <tr>
      <td>${escapeHtml(new Date(item.fecha).toLocaleString())}</td>
      <td>${escapeHtml(item.producto)}</td>
      <td>${escapeHtml(item.movimiento)}</td>
      <td>${escapeHtml(item.cantidad)}</td>
      <td>${escapeHtml(item.costo)}</td>
      <td>${escapeHtml(item.referencia)}</td>
      <td>${escapeHtml(item.motivo)}</td>
    </tr>
  `).join('') || '<tr><td colspan="7">No hay movimientos registrados.</td></tr>';
}

async function openMovementModal() {
  $('movementModal').classList.add('open');
  $('movementModal').setAttribute('aria-hidden', 'false');
  $('movementRows').innerHTML = '<tr><td colspan="7">Cargando movimientos...</td></tr>';
  try {
    const [inventoryMovements, atomizerMovements] = await Promise.all([
      req('/api/inventario/movimientos'),
      req('/api/inventario/atomizadores/movimientos')
    ]);
    renderMovements(inventoryMovements, atomizerMovements);
  } catch (error) {
    $('movementRows').innerHTML = `<tr><td colspan="7">No se pudieron cargar los movimientos: ${escapeHtml(error.message)}</td></tr>`;
    toast(error.message);
  }
}

function closeMovementModal() {
  $('movementModal').classList.remove('open');
  $('movementModal').setAttribute('aria-hidden', 'true');
}

$('openMovementModal').onclick = openMovementModal;
$('closeMovementModal').onclick = closeMovementModal;
$('movementModal').addEventListener('click', event => {
  if (event.target === $('movementModal')) closeMovementModal();
});

// ======================================================
// NUEVA VENTA
// ======================================================

function fillProductSelectors() {

  if (!$('saleProduct')) return;


  $('saleProduct').innerHTML =
      products.map(p => `
            <option value="${p.id}">
                ${p.nombre}
            </option>
        `).join('');


  fillSalePresentations();
}


function fillSalePresentations() {

  const p =
      products.find(
          x =>
              Number(x.id) ===
              Number(
                  $('saleProduct').value
              )
      );


  $('salePresentation').innerHTML =
      (p?.presentaciones || [])
          .map(x => `

                <option value="${x.id}">
                    ${x.tipo}
                    ${Number(x.volumenMl)} ml
                    · ${money(x.precio)}
                </option>

            `).join('');
}


$('saleProduct').onchange =
    fillSalePresentations;

let resolvedSaleCustomerDni = '';
let lastSaleCustomerDni = '';

$('saleClientDni').dataset.digitsOnly = '';
$('saleClientDni').addEventListener('input', () => {
  const dni = $('saleClientDni').value.trim();
  if (lastSaleCustomerDni && dni !== lastSaleCustomerDni) {
    $('saleClientName').value = '';
    $('saleClientLastName').value = '';
    $('saleClientEmail').value = '';
    $('saleClientPhone').value = '';
    $('saleClientAddress').value = '';
    updateSaleCallLink();
    resolvedSaleCustomerDni = '';
  }
  lastSaleCustomerDni = dni;
  $('saleClientStatus').className = 'customer-lookup';
  $('saleClientStatus').textContent = dni.length === 8
      ? 'Al salir del campo se buscará el DNI.'
      : 'Ingresa el DNI para buscar un cliente registrado.';
});

$('saleClientPhone').addEventListener('input', updateSaleCallLink);

function updateSaleCallLink() {
  const phone = $('saleClientPhone').value.trim();
  const callLink = $('saleCallClient');
  if (/^\d{9}$/.test(phone)) {
    callLink.href = `tel:+51${phone}`;
    callLink.hidden = false;
  } else {
    callLink.removeAttribute('href');
    callLink.hidden = true;
  }
}

$('saleClientDni').addEventListener('blur', async () => {
  const dni = $('saleClientDni').value.trim();
  if (!/^\d{8}$/.test(dni)) return;

  const status = $('saleClientStatus');
  status.className = 'customer-lookup loading';
  status.textContent = 'Buscando cliente...';

  try {
    const client = await req(`/api/clientes/dni/${encodeURIComponent(dni)}`);
    if ($('saleClientDni').value.trim() !== dni) return;
    $('saleClientName').value = client.nombre || '';
    $('saleClientLastName').value = client.apellido || '';
    $('saleClientEmail').value = client.correo || '';
    $('saleClientPhone').value = String(client.telefono || '').replace(/\D/g, '').slice(-9);
    $('saleClientAddress').value = client.direccion || '';
    updateSaleCallLink();
    resolvedSaleCustomerDni = dni;
    status.className = 'customer-lookup found';
    status.textContent = 'Cliente registrado: datos cargados. Puedes corregirlos para esta venta.';
  } catch (error) {
    if ($('saleClientDni').value.trim() !== dni) return;
    resolvedSaleCustomerDni = '';
    if (error.message.includes('404')) {
      $('saleClientPhone').value = '';
      updateSaleCallLink();
      status.className = 'customer-lookup not-found';
      status.textContent = 'DNI no registrado. Completa nombre, apellido, correo y celular; dirección es opcional.';
      return;
    }
    status.className = 'customer-lookup';
    status.textContent = `No se pudo consultar el DNI: ${error.message}`;
  }
});


async function setupSale() {

  if (!products.length) {
    await loadProducts();
  }

  fillProductSelectors();
}


$('saleForm').onsubmit =
    async event => {
      event.preventDefault();

      const b =
          $('makeSale');

      b.disabled = true;


      try {

        const d =
            await req(
                '/api/ventas',
                {
                  method: 'POST',

                  body: JSON.stringify({

                    descuento:
                        0,

                    metodoPago:
                    $('salePay').value,

                    observacion:
                    $('saleNotes').value,

                    cliente: {
                      nombre: $('saleClientName').value.trim(),
                      apellido: $('saleClientLastName').value.trim(),
                      dni: $('saleClientDni').value.trim(),
                      correo: $('saleClientEmail').value.trim(),
                      telefono: $('saleClientPhone').value.trim(),
                      direccion: $('saleClientAddress').value.trim() || null
                    },

                    canal:
                        'ADMIN',

                    items: [
                      {
                        productoId:
                            Number(
                                $('saleProduct').value
                            ),

                        presentacionId:
                            Number(
                                $('salePresentation').value
                            ),

                        cantidad:
                            Number(
                                $('saleQty').value
                            )
                      }
                    ]
                  })
                }
            );


        $('saleMsg').textContent =
            `Venta ${d.numeroVenta} registrada · ${money(d.total)}`;

        $('saleForm').reset();
        resolvedSaleCustomerDni = '';
        lastSaleCustomerDni = '';
        updateSaleCallLink();
        $('saleClientStatus').className = 'customer-lookup';
        $('saleClientStatus').textContent = 'Ingresa el DNI para buscar un cliente registrado.';

        toast(
            'Venta registrada'
        );


        loadDashboard();


      } catch (e) {

        $('saleMsg').textContent =
            e.message;

      } finally {

        b.disabled = false;
      }
    };


// ======================================================
// PEDIDOS
// ======================================================

let activeProofSale = null;

function ensureOrderModals() {
  if ($('proofModal')) return;
  document.body.insertAdjacentHTML('beforeend', `
    <div class="modal order-modal" id="proofModal" aria-hidden="true">
      <section class="modal-card proof-modal-card" role="dialog" aria-modal="true" aria-labelledby="proofModalTitle">
        <button class="close" type="button" data-close-order-modal aria-label="Cerrar">×</button>
        <small>Revisión de pago</small>
        <h2 id="proofModalTitle">Comprobante</h2>
        <p id="proofModalOrder"></p>
        <img id="proofModalImage" class="proof-modal-image" alt="Comprobante de pago del pedido">
        <div class="order-modal-actions">
          <button class="primary" id="confirmProofPayment" type="button">Confirmar pago</button>
          <a class="order-whatsapp-button" id="proofWhatsApp" target="_blank" rel="noopener noreferrer">Contactar por WhatsApp</a>
        </div>
      </section>
    </div>
    <div class="modal order-modal" id="voucherModal" aria-hidden="true">
      <section class="modal-card voucher-modal-card" role="dialog" aria-modal="true" aria-labelledby="voucherModalTitle">
        <button class="close" type="button" data-close-order-modal aria-label="Cerrar">×</button>
        <small>MYF Perfumes</small>
        <h2 id="voucherModalTitle">Voucher de venta</h2>
        <div id="orderVoucherPreview"></div>
        <p class="voucher-share-note">Guarda el voucher como PDF y adjúntalo en WhatsApp para compartirlo.</p>
        <div class="order-modal-actions voucher-actions">
          <button class="order-document-button" id="printOrderVoucher" type="button">Descargar / imprimir PDF</button>
          <a class="order-whatsapp-button" id="voucherWhatsApp" target="_blank" rel="noopener noreferrer">Enviar por WhatsApp</a>
        </div>
      </section>
    </div>
  `);
  document.querySelectorAll('[data-close-order-modal]').forEach(button => {
    button.addEventListener('click', () => closeOrderModal(button.closest('.order-modal')));
  });
  document.querySelectorAll('.order-modal').forEach(modal => {
    modal.addEventListener('click', event => {
      if (event.target === modal) closeOrderModal(modal);
    });
  });
  document.addEventListener('keydown', event => {
    if (event.key === 'Escape') {
      document.querySelectorAll('.order-modal.open').forEach(closeOrderModal);
    }
  });
  $('confirmProofPayment').onclick = () => {
    if (activeProofSale) confirmOrderPayment(activeProofSale.id);
  };
  $('printOrderVoucher').onclick = () => window.print();
}

function closeOrderModal(modal) {
  if (!modal) return;
  modal.classList.remove('open');
  modal.setAttribute('aria-hidden', 'true');
}

function openProofModal(sale, client) {
  ensureOrderModals();
  activeProofSale = sale;
  $('proofModalOrder').textContent = `${sale.numeroVenta} · ${money(sale.total)}`;
  $('proofModalImage').src = assetUrl(sale.comprobanteUrl);
  $('proofModalImage').alt = `Comprobante de pago del pedido ${sale.numeroVenta}`;
  const canConfirm = String(sale.estadoPago || '').toUpperCase() !== 'PAGADO'
      && String(sale.estado || '').toUpperCase() !== 'CANCELADO';
  $('confirmProofPayment').hidden = !canConfirm;
  $('confirmProofPayment').disabled = false;
  const phone = String(client?.telefono || '').replace(/\D/g, '');
  const whatsapp = $('proofWhatsApp');
  if (phone.length === 9) {
    const text = `Hola, te escribimos de MYF Perfumes respecto a tu pedido ${sale.numeroVenta}.`;
    whatsapp.href = `https://wa.me/51${phone}?text=${encodeURIComponent(text)}`;
    whatsapp.hidden = false;
  } else {
    whatsapp.removeAttribute('href');
    whatsapp.hidden = true;
  }
  $('proofModal').classList.add('open');
  $('proofModal').setAttribute('aria-hidden', 'false');
}

function openVoucherModal(sale, client) {
  ensureOrderModals();
  const itemRows = (sale.detalles || []).map(item => `
    <tr>
      <td>${escapeHtml(item.nombreProducto)}<small>${escapeHtml(item.tipoPresentacion)} · ${Number(item.volumenMl || 0)} ml</small></td>
      <td>${Number(item.cantidad || 0)}</td>
      <td>${money(item.precioUnitario)}</td>
      <td>${money(item.subtotal)}</td>
    </tr>
  `).join('');
  const customer = [sale.clienteNombre, sale.clienteApellido].filter(Boolean).join(' ');
  const phone = String(sale.clienteTelefono || client?.telefono || '').replace(/\D/g, '');
  const normalizedPhone = phone.length === 9 ? `51${phone}` : phone.startsWith('51') ? phone : '';
  const whatsapp = $('voucherWhatsApp');
  if (normalizedPhone) {
    const text = `Hola, te comparto el voucher de tu pedido ${sale.numeroVenta || `#${sale.id}`} de MYF Perfumes.`;
    whatsapp.href = `https://wa.me/${normalizedPhone}?text=${encodeURIComponent(text)}`;
    whatsapp.hidden = false;
  } else {
    whatsapp.removeAttribute('href');
    whatsapp.hidden = true;
  }
  $('orderVoucherPreview').innerHTML = `
    <article class="order-voucher-preview">
      <div class="order-voucher-heading"><div><strong>MYF Perfumes</strong><small>Voucher de venta</small></div></div>
      <h3>Pedido ${escapeHtml(sale.numeroVenta || `#${sale.id}`)}</h3>
      <p><b>Fecha:</b> ${escapeHtml(new Date(sale.fechaVenta).toLocaleString())}</p>
      <p><b>Cliente:</b> ${escapeHtml(customer || 'Venta administrativa')}</p>
      ${sale.clienteTelefono || client?.telefono ? `<p><b>Celular:</b> ${escapeHtml(sale.clienteTelefono || client.telefono)}</p>` : ''}
      <p><b>Método de pago:</b> ${escapeHtml(sale.metodoPago || '—')}</p>
      <p><b>Estado:</b> ${escapeHtml(sale.estado || '—')}</p>
      <p><b>Entrega:</b> ${escapeHtml(sale.tipoEntrega || '—')}</p>
      ${sale.direccionEntrega ? `<p><b>Dirección:</b> ${escapeHtml(sale.direccionEntrega)}</p>` : ''}
      <div class="table-wrap"><table><thead><tr><th>Producto</th><th>Cant.</th><th>Precio</th><th>Subtotal</th></tr></thead><tbody>${itemRows}</tbody></table></div>
      <div class="order-voucher-total"><span>Subtotal ${money(sale.subtotal)}</span><span>Descuento ${money(sale.descuento)}</span><strong>Total ${money(sale.total)}</strong></div>
    </article>
  `;
  $('voucherModal').classList.add('open');
  $('voucherModal').setAttribute('aria-hidden', 'false');
}

async function confirmOrderPayment(id) {
  const button = $('confirmProofPayment');
  button.disabled = true;
  try {
    await req(`/api/ventas/${id}/pago/confirmar`, { method: 'PUT' });
    closeOrderModal($('proofModal'));
    activeProofSale = null;
    toast('Pago confirmado; el pedido pasó a confirmado');
    await Promise.all([loadOrders(), loadDashboard()]);
  } catch (e) {
    toast(e.message);
    button.disabled = false;
  }
}

ensureOrderModals();

async function loadOrders() {
  try {
    const [sales, authClients] = await Promise.all([
      req('/api/ventas'),
      req('/api/clientes')
    ]);
    orders = Array.isArray(sales) ? sales : [];
    const clientsById = new Map((Array.isArray(authClients) ? authClients : [])
        .map(client => [Number(client.id), client]));

    $('ordersList').innerHTML = orders.map(sale => {
      const channel = String(sale.canal || '').toUpperCase();
      const isAdminSale = channel === 'ADMIN';
      const state = String(sale.estado || '').toUpperCase();
      const paymentState = String(sale.estadoPago || (isAdminSale ? 'PAGADO' : 'PENDIENTE')).toUpperCase();
      const client = sale.usuarioId ? clientsById.get(Number(sale.usuarioId)) : null;
      const customerName = [sale.clienteNombre, sale.clienteApellido].filter(Boolean).join(' ');
      const customerSummary = sale.clienteDni
          ? `${escapeHtml(customerName)} · DNI ${escapeHtml(sale.clienteDni)}${sale.clienteCorreo ? ` · ${escapeHtml(sale.clienteCorreo)}` : ''}`
          : client
              ? `${escapeHtml(client.nombre)} ${escapeHtml(client.apellido)} · ${escapeHtml(client.correo)}`
              : (sale.usuarioId ? `Usuario #${escapeHtml(sale.usuarioId)}` : 'Venta directa');
      const customerAddress = sale.clienteDireccion
          ? `<p><small>Dirección</small><br>${escapeHtml(sale.clienteDireccion)}</p>`
          : '';
      const shippingState = ['ENVIANDO', 'PREPARANDO', 'LISTO'].includes(state)
          || (isAdminSale && state === 'REGISTRADA');
      const displayedState = isAdminSale && state === 'REGISTRADA' ? 'ENVIANDO' : state;
      const stateActions = state === 'CONFIRMADO' && paymentState === 'PAGADO'
          ? [['ENVIANDO', 'Marcar enviando'], ['CANCELADO', 'Cancelar']]
          : state === 'CONFIRMADO'
              ? []
          : shippingState
              ? [['ENTREGADO', 'Marcar entregado'], ['CANCELADO', 'Cancelar']]
              : [];
      const proofButton = !isAdminSale && sale.comprobanteUrl
          ? `<button class="order-document-button" type="button" data-show-proof="${Number(sale.id)}">Ver comprobante</button>`
          : (!isAdminSale && !sale.comprobanteUrl ? '<span class="order-no-proof">Sin comprobante</span>' : '');
      const voucherButton = isAdminSale || paymentState === 'PAGADO'
          ? `<button class="order-document-button" type="button" data-show-voucher="${Number(sale.id)}">Ver voucher</button>`
          : '';
      return `
        <article class="order-card">
          <div class="order-summary">
            <h4>${escapeHtml(sale.numeroVenta)} · ${money(sale.total)}</h4>
            <small>${escapeHtml(new Date(sale.fechaVenta).toLocaleString())} · ${escapeHtml(channel)}</small>
            <p><b>Entrega:</b> ${escapeHtml(sale.tipoEntrega || (isAdminSale ? 'VENTA DIRECTA' : 'RECOJO'))}</p>
            ${sale.direccionEntrega ? `<p><b>Dirección de entrega:</b> ${escapeHtml(sale.direccionEntrega)}</p>` : ''}
            <p><b>Método de pago:</b> ${escapeHtml(sale.metodoPago || '—')}</p>
            <p><b>Pago:</b> <span class="order-payment-state ${paymentState === 'PAGADO' ? 'paid' : 'pending'}">${escapeHtml(paymentState)}</span></p>
            <div class="order-document-actions">${proofButton}${voucherButton}</div>
            <div class="order-items">${(sale.detalles || []).map(item => `
              ${escapeHtml(item.nombreProducto)} · ${escapeHtml(item.tipoPresentacion)} ${Number(item.volumenMl || 0)} ml × ${Number(item.cantidad || 0)}
            `).join('<br>')}</div>
          </div>
          <div class="order-customer">
            <small>Cliente</small>
            <div>${customerSummary}</div>
            ${customerAddress}
          </div>
          <div class="order-state-actions">
            <small>Estado del pedido</small>
            <strong class="order-current-state">${escapeHtml(displayedState)}</strong>
            <div class="order-state-buttons">${stateActions.map(([next, label]) => `
              <button class="order-state-button ${next === 'CANCELADO' ? 'cancel' : ''}" type="button"
                data-order-state="${Number(sale.id)}" data-next-state="${next}">${label}</button>
            `).join('') || '<span class="order-terminal-state">Sin acciones pendientes</span>'}</div>
          </div>
        </article>
      `;
    }).join('') || 'Sin pedidos';

    $('ordersList').onclick = event => {
      const button = event.target.closest('button[data-order-state], button[data-show-proof], button[data-show-voucher]');
      if (!button) return;
      const saleId = Number(button.dataset.orderState || button.dataset.showProof || button.dataset.showVoucher);
      const sale = orders.find(item => Number(item.id) === saleId);
      if (!sale) return;
      if (button.hasAttribute('data-show-proof')) {
        openProofModal(sale, clientsById.get(Number(sale.usuarioId)));
      } else if (button.hasAttribute('data-show-voucher')) {
        openVoucherModal(sale, clientsById.get(Number(sale.usuarioId)));
      } else {
        changeOrder(saleId, button.dataset.nextState);
      }
    };
  } catch (e) {
    toast(e.message);
  }
}
async function changeOrder(
    id,
    state
) {
  if (state === 'CANCELADO' && !window.confirm('¿Confirmas cancelar este pedido? El stock se reintegrará.')) return;
  try {
    await req(`/api/ventas/${id}/estado`, {
      method: 'PUT',
      body: JSON.stringify({ estado: state })
    });
    toast('Estado actualizado');
    await Promise.all([loadOrders(), loadInventory(), loadDashboard()]);
  } catch (e) {
    toast(e.message);
  }
}


$('reloadOrders').onclick =
    loadOrders;


// ======================================================
// CLIENTES
// ======================================================

async function loadClients() {

  try {

    const c =
        await req(
            '/api/clientes'
        );


    $('clientRows').innerHTML =
        c.map(x => `

                <tr>

                    <td>
                        <b>
                            ${escapeHtml(x.nombre)} ${escapeHtml(x.apellido || '')}
                        </b>
                    </td>

                    <td>
                        ${escapeHtml(x.dni || '—')}
                    </td>

                    <td>
                        ${escapeHtml(x.correo || '—')}
                    </td>

                    <td>
                        ${escapeHtml(x.telefono || '—')}
                    </td>

                    <td>
                        ${escapeHtml(x.direccion || '—')}
                    </td>

                </tr>

            `).join('')

        ||

        '<tr><td colspan="5">Aún no hay clientes registrados.</td></tr>';


  } catch (e) {

    toast(e.message);
  }
}


// ======================================================
// ALERTAS
// ======================================================

async function loadAlerts() {

  try {

    const a =
        await req(
            '/api/alertas'
        );

    renderAlerts(
        a,
        $('alertsList')
    );
    renderAlerts(a, $('notificationsList'));


  } catch (e) {

    toast(e.message);
  }
}


function renderAlerts(a, el) {
  const alertRows = a || [];
  if (el.id === 'notificationsList') {
    const count = alertRows.length;
    $('notificationCount').textContent = count > 99 ? '99+' : count;
    $('notificationCount').hidden = count === 0;
    $('notificationsButton').setAttribute('aria-label', `Notificaciones: ${count} pendientes`);
  }

  el.innerHTML =
      alertRows
          .map(x => {
            const product = products.find(item => Number(item.id) === Number(x.productoId));
            const title = x.tipo === 'APERTURABOTELLA'
                ? 'Botella abierta'
                : x.tipo === 'STOCKDEBOTELLABAJO'
                    ? 'Stock de botellas bajo'
                    : 'Volumen bajo de decant';
            const productLabel = product?.nombre
                ? `${escapeHtml(product.nombre)} · #${escapeHtml(x.productoId)}`
                : `Producto #${escapeHtml(x.productoId)}`;

            return `
              <div class="alert-item ${Number(x.stockActual) === 0 ? 'danger' : ''}">
                <div>
                  <b>${title}</b><br>
                  <small>${productLabel} · ${escapeHtml(x.stockActual)}/${escapeHtml(x.stockMinimo)} ${x.unidad === 'ML' ? 'ml' : 'u.'}</small>
                  <div>${escapeHtml(x.mensaje)}</div>
                </div>
                <div class="alert-actions">
                  <button class="row-action" type="button" data-alert-inventory="${Number(x.productoId)}">Ver inventario</button>
                  ${x.tipo === 'APERTURABOTELLA'
                    ? `<button class="row-action" type="button" data-alert-dismiss="${Number(x.id)}">Cerrar aviso</button>`
                    : ''}
                </div>
              </div>
            `;
          }).join('')

      ||

      '<p>Sin alertas pendientes.</p>';

  el.querySelectorAll('[data-alert-inventory]').forEach(button => {
    button.onclick = () => showInventoryProduct(Number(button.dataset.alertInventory));
  });
  el.querySelectorAll('[data-alert-dismiss]').forEach(button => {
    button.onclick = async () => {
      try {
        await req(`/api/alertas/${button.dataset.alertDismiss}/atender`, { method: 'PUT' });
        await loadAlerts();
        await loadDashboard();
      } catch (e) {
        toast(e.message);
      }
    };
  });
}


$('reloadAlerts').onclick =
    loadAlerts;


// ======================================================
// REPORTES
// ======================================================

async function loadReports() {
  loadPurchaseReports();

  try {
    const [dash, daily, productsSold] = await Promise.all([
      req('/api/reportes/dashboard'),
      req('/api/reportes/ventas'),
      req('/api/reportes/productos?agrupar=true')
    ]);

    $('reportStats').innerHTML = statsHtml(dash);
    const dailyRows = (Array.isArray(daily) ? daily : [])
        .map(row => {
          const date = String(row.fecha || '').slice(0, 10);
          return {
            dateKey: date,
            label: /^\d{4}-\d{2}-\d{2}$/.test(date)
                ? new Date(`${date}T00:00:00`).toLocaleDateString('es-PE', { day: '2-digit', month: '2-digit' })
                : date,
            sales: Number(row.cantidadVentas || 0),
            revenue: Number(row.totalVentas || 0)
          };
        })
        .filter(row => /^\d{4}-\d{2}-\d{2}$/.test(row.dateKey))
        .sort((a, b) => a.dateKey.localeCompare(b.dateKey))
        .slice(-14);
    $('dailyReports').innerHTML = dailyRows.length
        ? dashboardChartSvg(dailyRows, 'sales', '#14233e', 'Ventas por día') +
            '<p class="chart-caption">Cantidad de ventas registradas por fecha.</p>'
        : '<p class="chart-empty">Sin ventas registradas.</p>';

    const groupedProducts = new Map();
    (Array.isArray(productsSold) ? productsSold : []).forEach(item => {
      const key = item.productoId != null
          ? `id:${item.productoId}`
          : `name:${normalizeSearchTerm(item.nombreProducto)}`;
      const product = groupedProducts.get(key) || {
        nombre: item.nombreProducto || 'Producto',
        cantidad: 0,
        total: 0
      };
      product.cantidad += Number(item.cantidadVendida || 0);
      product.total += Number(item.totalVendido || 0);
      groupedProducts.set(key, product);
    });
    const topProducts = [...groupedProducts.values()]
        .sort((a, b) => b.cantidad - a.cantidad)
        .slice(0, 10);
    $('productReports').innerHTML = renderProductSalesBars(topProducts);

  } catch (e) {
    toast(e.message);
  }
}

function renderProductSalesBars(productsSold) {
  if (!productsSold.length) return '<p class="chart-empty">Sin productos vendidos.</p>';
  const maxQuantity = Math.max(1, ...productsSold.map(product => product.cantidad));
  return productsSold.map(product => {
    const width = Math.max(3, Math.round((product.cantidad / maxQuantity) * 100));
    return `<article class="product-sales-row">
      <div class="product-sales-label"><b>${escapeHtml(product.nombre)}</b><strong>${product.cantidad} un.</strong></div>
      <div class="product-sales-track" role="img" aria-label="${escapeHtml(product.nombre)}: ${product.cantidad} unidades">
        <span style="width:${width}%"></span>
      </div>
      <small>Ingresos ${money(product.total)}</small>
    </article>`;
  }).join('');
}


function statsHtml(d) {

  return `

        <div class="stat">

            <small>
                Ventas hoy
            </small>

            <strong>
                ${d.ventasHoy || 0}
            </strong>

        </div>


        <div class="stat">

            <small>
                Ingresos hoy
            </small>

            <strong>
                ${money(d.ingresosHoy)}
            </strong>

        </div>


        <div class="stat">

            <small>
                Unidades
            </small>

            <strong>
                ${d.unidadesHoy || 0}
            </strong>

        </div>


        <div class="stat">

            <small>
                Botellas
            </small>

            <strong>
                ${d.botellasHoy || 0}
            </strong>

        </div>


        <div class="stat">

            <small>
                Decants
            </small>

            <strong>
                ${d.decantsHoy || 0}
            </strong>

        </div>
    `;
}


// ======================================================
// DASHBOARD
// ======================================================

async function loadDashboard() {
  const endpoints = [
    '/api/inventario', '/api/alertas', '/api/admin/productos',
    '/api/ventas', '/api/inventario/pedidos'
  ];
  const results = await Promise.allSettled(endpoints.map(path => req(path)));
  const data = results.map(result => result.status === 'fulfilled' ? result.value : null);
  const [inv, alerts, catalog, sales, purchases] = data;
  const unavailable = '<p class="dashboard-empty">Servicio temporalmente no disponible.</p>';
  const list = value => Array.isArray(value) ? value : [];
  const inventory = list(inv);
  const alertRows = list(alerts);
  const productRows = list(catalog);
  const saleRows = list(sales);
  const purchaseRows = list(purchases);
  const pendingAlerts = alertRows.filter(a => !['ATENDIDA', 'RESUELTA', 'CERRADA'].includes(String(a.estado || '').toUpperCase())).length;
  const pendingOrders = saleRows.filter(v => ['PENDIENTE', 'CONFIRMADO', 'ENVIANDO', 'PREPARANDO', 'LISTO', 'REGISTRADA'].includes(String(v.estado || '').toUpperCase())).length;
  const metric = (available, value) => available ? value : '—';
  const today = new Date();
  const todayKey = `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}-${String(today.getDate()).padStart(2, '0')}`;
  const todaySales = saleRows.filter(sale => String(sale.fechaVenta || '').slice(0, 10) === todayKey
      && String(sale.estado || '').toUpperCase() !== 'CANCELADO');
  const todayIncome = todaySales
      .filter(sale => String(sale.estadoPago || '').toUpperCase() === 'PAGADO')
      .reduce((total, sale) => total + Number(sale.total || 0), 0);
  const todayExpenses = purchaseRows
      .filter(purchase => String(purchase.fechaPedido || '').slice(0, 10) === todayKey)
      .reduce((total, purchase) => total + Number(purchase.totalCosto || 0), 0);

  $('dashboardStats').innerHTML = `
    <button class="stat stat-clickable" type="button" data-tab-jump="reportes" aria-label="Ver reportes de gastos de hoy"><small>Gastos hoy</small><strong>${metric(!!purchases, purchases ? money(todayExpenses) : '—')}</strong></button>
    <button class="stat stat-clickable" type="button" data-tab-jump="reportes" aria-label="Ver reportes de ingresos de hoy"><small>Ingresos hoy</small><strong>${metric(!!sales, sales ? money(todayIncome) : '—')}</strong></button>
    <button class="stat stat-clickable" type="button" data-tab-jump="pedidos" aria-label="Ver pedidos pendientes"><small>Pedidos pendientes</small><strong>${metric(!!sales, pendingOrders)}</strong></button>
    <button class="stat stat-clickable" type="button" data-tab-jump="alertas" aria-label="Ver alertas abiertas"><small>Alertas abiertas</small><strong>${metric(!!alerts, pendingAlerts)}</strong></button>
  `;

  if (inv) inventories = inventory;
  if (catalog) products = productRows;

  const attention = productRows.map(p => ({ p, i: invForFrom(inventory, p.id) }))
    .filter(({ p, i }) => {
      const prs = list(p.presentaciones);
      const lowBottles = prs.some(z => z.tipo === 'BOTELLA') && Number(i.stockActual || 0) <= Number(i.stockMinimo ?? 2);
      const lowMl = prs.some(z => String(z.tipo).startsWith('DECANT_')) && Number(i.volumenDecantMl || 0) <= Number(i.volumenDecantMinimoMl ?? 20);
      return lowBottles || lowMl;
    }).slice(0, 8);
  $('dashboardInventory').innerHTML = !inv || !catalog ? unavailable : (attention.map(({ p, i }) => `
    <div class="report-row"><span>${escapeHtml(p.nombre)}<br><small>${Number(i.stockActual || 0)} UND · ${Number(i.volumenDecantMl || 0)} ML</small></span>
      <b>${Number(i.stockActual || 0) <= Number(i.stockMinimo ?? 2) ? 'Botellas bajas' : 'Volumen bajo'}</b></div>
  `).join('') || '<p>Inventario sobre los mínimos establecidos.</p>');

  if (alerts) {
    renderAlerts(alertRows, $('alertsList'));
    renderAlerts(alertRows, $('notificationsList'));
    renderAlerts(alertRows.slice(0, 5), $('dashboardAlerts'));
  }
  else $('dashboardAlerts').innerHTML = unavailable;

  dashboardDailyRows = results[3].status === 'fulfilled'
      ? buildDashboardDailyRows(saleRows)
      : null;
  dashboardPurchaseRows = results[4].status === 'fulfilled' ? purchaseRows : null;
  $('dailyRevenueRange').onchange = renderDashboardCharts;
  $('dailyCostRange').onchange = renderDashboardCharts;
  renderDashboardCharts();

  const failures = results.filter(result => result.status === 'rejected').length;
  if (failures) toast(`${failures} sección(es) del dashboard no pudieron cargar`);
}

function buildDashboardDailyRows(sales) {
  const daily = new Map();
  sales.forEach(sale => {
    const date = String(sale.fechaVenta || '').slice(0, 10);
    if (!/^\d{4}-\d{2}-\d{2}$/.test(date) || String(sale.estado || '').toUpperCase() === 'CANCELADO') return;
    const row = daily.get(date) || { fecha: date, cantidadVentas: 0, totalVentas: 0 };
    row.cantidadVentas += 1;
    if (String(sale.estadoPago || '').toUpperCase() === 'PAGADO') row.totalVentas += Number(sale.total || 0);
    daily.set(date, row);
  });
  return [...daily.values()];
}

function renderDashboardCharts() {
  const unavailable = '<p class="dashboard-empty">Servicio temporalmente no disponible.</p>';
  if (dashboardDailyRows === null) {
    $('dailyRevenueChart').innerHTML = unavailable;
  } else {
    const days = Number($('dailyRevenueRange').value || 7);
    const byDate = new Map(dashboardDailyRows.map(row => [String(row.fecha || '').slice(0, 10), row]));
    const today = new Date();
    const rows = [];
    for (let offset = days - 1; offset >= 0; offset--) {
      const date = new Date(today.getFullYear(), today.getMonth(), today.getDate() - offset);
      const dateKey = `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
      const report = byDate.get(dateKey) || {};
      rows.push({
        dateKey,
        label: date.toLocaleDateString('es-PE', { day: '2-digit', month: '2-digit' }),
        revenue: Number(report.totalVentas || 0)
      });
    }

    $('dailyRevenueChart').innerHTML = dashboardChartSvg(rows, 'revenue', '#14233e', 'Ingresos', true) +
      (rows.some(row => row.revenue > 0) ? '' : '<p class="chart-empty">Sin ingresos confirmados en este periodo.</p>');
  }

  if (dashboardPurchaseRows === null) {
    $('dailyCostChart').innerHTML = unavailable;
    return;
  }
  const days = Number($('dailyCostRange').value || 7);
  const costsByDate = new Map();
  dashboardPurchaseRows.forEach(purchase => {
    const date = String(purchase.fechaPedido || '').slice(0, 10);
    if (!/^\d{4}-\d{2}-\d{2}$/.test(date)) return;
    costsByDate.set(date, (costsByDate.get(date) || 0) + Number(purchase.totalCosto || 0));
  });
  const today = new Date();
  const costRows = [];
  for (let offset = days - 1; offset >= 0; offset--) {
    const date = new Date(today.getFullYear(), today.getMonth(), today.getDate() - offset);
    const dateKey = `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
    costRows.push({
      dateKey,
      label: date.toLocaleDateString('es-PE', { day: '2-digit', month: '2-digit' }),
      cost: costsByDate.get(dateKey) || 0
    });
  }
  $('dailyCostChart').innerHTML = dashboardChartSvg(costRows, 'cost', '#2b8061', 'Costos', true) +
    (costRows.some(row => row.cost > 0) ? '' : '<p class="chart-empty">Sin costos registrados en este periodo.</p>');
}

function dashboardChartSvg(rows, key, color, title, isCurrency = false) {
  const width = 680;
  const height = 260;
  const left = 58;
  const right = 18;
  const top = 20;
  const bottom = 42;
  const plotWidth = width - left - right;
  const plotHeight = height - top - bottom;
  const maxValue = Math.max(1, ...rows.map(row => row[key]));
  const points = rows.map((row, index) => ({
    ...row,
    x: left + (plotWidth * index) / Math.max(1, rows.length - 1),
    y: top + plotHeight * (1 - row[key] / maxValue)
  }));
  const line = points.map(point => `${point.x},${point.y}`).join(' ');
  const area = `${left},${top + plotHeight} ${line} ${left + plotWidth},${top + plotHeight}`;
  const grid = Array.from({ length: 5 }, (_, index) => {
    const y = top + (plotHeight * index) / 4;
    const value = maxValue * (1 - index / 4);
    const label = isCurrency ? `S/ ${Math.round(value)}` : Math.round(value);
    return `<g class="chart-grid"><line x1="${left}" y1="${y}" x2="${left + plotWidth}" y2="${y}"></line><text x="${left - 10}" y="${y + 4}" text-anchor="end">${label}</text></g>`;
  }).join('');
  const labelStep = Math.max(1, Math.ceil(points.length / 7));
  const labels = points.map((point, index) =>
    index % labelStep === 0 || index === points.length - 1
      ? `<text class="chart-date" x="${point.x}" y="${height - 12}" text-anchor="middle">${point.label}</text>`
      : ''
  ).join('');
  const dots = points.map(point =>
    `<circle cx="${point.x}" cy="${point.y}" r="3.5"><title>${point.dateKey}: ${isCurrency ? money(point[key]) : `${point[key]} ventas`}</title></circle>`
  ).join('');

  return `<svg class="sales-chart" viewBox="0 0 ${width} ${height}" role="img" aria-label="${title}">
    ${grid}
    <polygon class="chart-area" points="${area}" style="fill:${color}"></polygon>
    <polyline class="chart-line" points="${line}" style="stroke:${color}"></polyline>
    <g class="chart-dots" style="fill:${color}">${dots}</g>
    ${labels}
  </svg>`;
}

function invForFrom(arr, id) {

  return arr.find(
      x =>
          Number(x.productoId) ===
          Number(id)
  ) || {

    stockActual: 0,

    stockMinimo: 2,

    volumenDecantMl: 0,

    volumenDecantMinimoMl: 20
  };
}


// ======================================================
// INICIAR
// ======================================================

showApp();











