const API_BASE = window.MYF_API ?? '';

const $ = id => document.getElementById(id);

function assetUrl(path) {
  if (!path) return '';

  try {
    const apiUrl = API_BASE ? new URL(API_BASE) : null;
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

let products = [],
    allProducts = [],
    filtered = [],
    currentProduct = null,
    selectedPresentation = null,
    detailQty = 1,
    detailStockLimitReached = false;
let inventoryByProduct = new Map();

let cart = JSON.parse(localStorage.getItem('myf_cart') || '[]');

const money = n => `S/ ${Number(n || 0).toFixed(2)}`;

const placeholder =
    `<div class="placeholder-bottle"><span>MYF</span></div>`;


function imgHtml(p) {

  if (!p.imagenUrl) {
    return placeholder;
  }

  return `
        <img
            src="${esc(assetUrl(p.imagenUrl))}"
            alt="${esc(p.nombre)}"
            onerror="this.onerror=null; this.style.display='none';"
        >
    `;
}


function esc(v = '') {
  return String(v).replace(
      /[&<>'"]/g,
      c => ({
        '&': '&amp;',
        '<': '&lt;',
        '>': '&gt;',
        "'": '&#39;',
        '"': '&quot;'
      }[c])
  );
}


async function get(path) {

  const headers = {};
  if (storeToken) headers.Authorization = `Bearer ${storeToken}`;
  const r = await fetch(API_BASE + path, { headers });

  const text = await r.text();

  let d;

  try {
    d = text ? JSON.parse(text) : null;
  } catch {
    d = text;
  }

  if (!r.ok) {
    throw new Error(d?.error || `HTTP ${r.status}`);
  }

  return d;
}


async function post(path, body) {

  const headers = { 'Content-Type': 'application/json' };
  if (storeToken) headers.Authorization = `Bearer ${storeToken}`;

  const r = await fetch(
      API_BASE + path,
      {
        method: 'POST',
        headers,
        body: JSON.stringify(body)
      }
  );

  const text = await r.text();

  let d;

  try {
    d = text ? JSON.parse(text) : null;
  } catch {
    d = text;
  }

  if (!r.ok) {
    throw new Error(d?.error || `HTTP ${r.status}`);
  }

  return d;
}

async function put(path, body) {
  const headers = { 'Content-Type': 'application/json' };
  if (storeToken) headers.Authorization = `Bearer ${storeToken}`;

  const response = await fetch(API_BASE + path, {
    method: 'PUT',
    headers,
    body: JSON.stringify(body)
  });
  const text = await response.text();
  let data;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = text;
  }
  if (!response.ok) {
    throw new Error(data?.error || text || `HTTP ${response.status}`);
  }
  return data;
}


// ======================================================
// CATÁLOGO
// ======================================================

let featuredProductIndex = 0;
function renderFeaturedProduct() {
  const featured = products.slice(0, 8);
  if (!featured.length) return;
  featuredProductIndex = (featuredProductIndex + featured.length) % featured.length;
  const product = featured[featuredProductIndex];
  const image = $('heroImage');
  if (product.imagenUrl) {
    image.src = assetUrl(product.imagenUrl);
    image.alt = product.nombre;
    image.hidden = false;
  } else {
    image.removeAttribute('src');
    image.alt = product.nombre;
    image.hidden = true;
  }
  $('heroName').textContent = product.nombre;
  $('heroBrand').textContent = product.marca || 'MYF Perfumes';
  $('heroFeature').dataset.productId = product.id;
  $('heroDots').innerHTML = featured.map((item, index) =>
    `<button type="button" class="hero-dot ${index === featuredProductIndex ? 'active' : ''}" data-feature-index="${index}" aria-label="Ver ${esc(item.nombre)}"></button>`
  ).join('');
  document.querySelectorAll('[data-feature-index]').forEach(dot => {
    dot.onclick = () => { featuredProductIndex = Number(dot.dataset.featureIndex); renderFeaturedProduct(); };
  });
}
$('heroPrev').onclick = () => { featuredProductIndex--; renderFeaturedProduct(); };
$('heroNext').onclick = () => { featuredProductIndex++; renderFeaturedProduct(); };
$('heroFeature').onclick = () => openProduct(Number($('heroFeature').dataset.productId));

async function loadCatalog() {

  $('catalogProducts').innerHTML =
      '<div class="loading-card">Cargando catálogo...</div>';

  try {

    const [ps, inventory] = await Promise.all([
      get('/api/productos'),
      get('/api/inventario/publico/disponibilidad')
    ]);

    inventoryByProduct = new Map(
        (inventory || []).map(item => [Number(item.productoId), item])
    );
    allProducts = ps || [];
    products = allProducts.filter(hasAvailablePresentation);
    renderFeaturedProduct();

    buildCatalogFilters();
    applyFilters();
    renderCart();

  } catch (e) {

    $('catalogProducts').innerHTML = `
            <div class="empty-state">
                <b>No se pudo cargar el catálogo.</b><br>
                ${esc(e.message)}<br>
                <small>
                    Verifica que Gateway (8080), Product Service e Inventory Service estén encendidos.
                </small>
            </div>
        `;

    $('productCount').textContent =
        'Catálogo no disponible';
  }
}


function buildCatalogFilters() {

  const b = $('filterBrand');
  const c = $('filterCategory');

  const oldB = b.value;
  const oldC = c.value;

  b.innerHTML =
      '<option value="">Todas las marcas</option>' +
      [...new Set(
          products
              .map(p => p.marca)
              .filter(Boolean)
      )]
          .sort()
          .map(x =>
              `<option>${esc(x)}</option>`
          )
          .join('');

  c.innerHTML =
      '<option value="">Todas las categorías</option>' +
      [...new Set(
          products
              .map(p => p.categoria)
              .filter(Boolean)
      )]
          .sort()
          .map(x =>
              `<option>${esc(x)}</option>`
          )
          .join('');

  b.value = oldB;
  c.value = oldC;
}


function availability(p, pr) {
  const stock = inventoryByProduct.get(Number(p.id));
  if (!stock) {
    return { ok: false, qty: 0, label: 'Agotado', level: 'out' };
  }

  let qty = 0;
  if (pr.tipo === 'BOTELLA') {
    qty = Number(stock.stockActual || 0);
  } else {
    const unitMl = Number(pr.volumenMl || 0);
    const preparedQty = pr.tipo === 'DECANT_10ML'
        ? Number(stock.stockDecant10 || 0)
        : pr.tipo === 'DECANT_5ML'
            ? Number(stock.stockDecant5 || 0)
            : 0;
    const bottleMl = Number(
        (p.presentaciones || []).find(item => item.tipo === 'BOTELLA')?.volumenMl || 0
    );
    const availableMl = Number(stock.volumenDecantMl || 0) +
        Number(stock.stockActual || 0) * bottleMl;
    qty = unitMl > 0 ? preparedQty + Math.floor(availableMl / unitMl) : 0;
  }

  qty = Math.max(0, qty);
  return {
    ok: qty > 0,
    qty,
    label: qty > 0 ? `${qty} disponible(s)` : 'Agotado',
    level: qty > 0 ? (qty === 1 ? 'low' : 'ok') : 'out'
  };
}

function hasAvailablePresentation(p) {
  return (p.presentaciones || []).some(pr => availability(p, pr).ok);
}

function productState(p) {
  return {
    label: hasAvailablePresentation(p) ? 'Disponible' : 'Agotado',
    level: hasAvailablePresentation(p) ? 'ok' : 'out'
  };
}


function minPrice(p) {

  const a =
      (p.presentaciones || [])
          .map(
              x => Number(x.precio)
          );

  return a.length
      ? Math.min(...a)
      : 0;
}


function formatPresentations(p) {

  const a =
      (p.presentaciones || []);

  return a
      .map(
          x =>
              x.tipo === 'BOTELLA'
                  ? `${Number(x.volumenMl)} ml`
                  : `Decant ${Number(x.volumenMl)} ml`
      )
      .join(' · ');
}


function renderProducts() {
  $('productCount').textContent = `${filtered.length} ${filtered.length === 1 ? 'perfume' : 'perfumes'}`;
  if (!filtered.length) {
    $('catalogProducts').innerHTML = '<div class="empty-state">No encontramos perfumes con esos filtros.</div>';
    return;
  }
  $('catalogProducts').innerHTML = filtered.map(p => {
    const status = productState(p);
    return `
      <article class="product-card" data-open-product="${p.id}" tabindex="0" aria-label="Ver detalles de ${esc(p.nombre)}">
        <span class="stock-pill ${status.level}">${status.label}</span>
        <div class="product-media">${imgHtml(p)}</div>
        <div class="product-body">
          <div class="product-brand">${esc(p.marca || 'MYF Perfumes')}</div>
          <h3 class="product-name" title="${esc(p.nombre)}">${esc(p.nombre)}</h3>
          <div class="product-meta">${esc(p.categoria || 'Perfumes')} &middot; ${esc(p.genero || 'UNISEX')}</div>
          <div class="product-price">Desde ${money(minPrice(p))}</div>
          <button class="product-action" type="button" data-open-details="${p.id}">A\u00f1adir al carrito +</button>
        </div>
      </article>`;
  }).join('');
  document.querySelectorAll('.product-card[data-open-product]').forEach(card => {
    card.addEventListener('click', event => {
      if (event.target.closest('[data-open-details]')) return;
      openProduct(Number(card.dataset.openProduct));
    });
    card.addEventListener('keydown', event => {
      if ((event.key === 'Enter' || event.key === ' ') && event.target === card) {
        event.preventDefault();
        openProduct(Number(card.dataset.openProduct));
      }
    });
  });
  document.querySelectorAll('[data-open-details]').forEach(button => {
    button.addEventListener('click', event => {
      event.stopPropagation();
      openProduct(Number(button.dataset.openDetails));
    });
  });
}

function applyFilters() {

  const q =
      $('searchProduct')
          .value
          .trim()
          .toLowerCase();

  const brand =
      $('filterBrand').value;

  const category =
      $('filterCategory').value;

filtered =
      products.filter(p => {

        const prs =
            p.presentaciones || [];

        return (

            (
                !q ||
                `${p.nombre} ${p.marca || ''}`
                    .toLowerCase()
                    .includes(q)
            )

            &&

            (
                !brand ||
                p.marca === brand
            )

            &&

            (
                !category ||
                p.categoria === category
            )
);
      });

  renderProducts();
}


['searchProduct', 'filterBrand', 'filterCategory'].forEach(id => {
  $(id).addEventListener(id === 'searchProduct' ? 'input' : 'change', applyFilters);
});
$('clearFilters').onclick = () => {
  $('searchProduct').value = '';
  $('filterBrand').value = '';
  $('filterCategory').value = '';
  applyFilters();
};
$('filterButton').setAttribute('aria-expanded', String(!window.matchMedia('(max-width: 760px)').matches));
$('filterButton').onclick = () => {
  const open = $('filtersPanel').classList.toggle('open');
  $('filterButton').setAttribute('aria-expanded', String(open));
};
$('openSearch').onclick = () => {
  location.hash = 'catalogo';
  $('filtersPanel').classList.add('open');
  $('filterButton').setAttribute('aria-expanded', 'true');
  setTimeout(() => $('searchProduct').focus(), 300);
};

// ======================================================
// DETALLE DEL PRODUCTO
// ======================================================

function openProduct(id) {

  currentProduct =
      products.find(
          x => Number(x.id) === id
      );

  if (!currentProduct) return;

  detailQty = 1;
  detailStockLimitReached = false;

  const active =
      (currentProduct.presentaciones || []);

  selectedPresentation =
      active.find(
          x =>
              availability(
                  currentProduct,
                  x
              ).ok
      )
      ||
      active[0]
      ||
      null;

  renderProductDetail();

  $('productOverlay')
      .classList
      .add('open');

  $('productPanel')
      .classList
      .add('open');

  $('productPanel')
      .setAttribute(
          'aria-hidden',
          'false'
      );
}


function closeProduct() {

  $('productOverlay')
      .classList
      .remove('open');

  $('productPanel')
      .classList
      .remove('open');

  $('productPanel')
      .setAttribute(
          'aria-hidden',
          'true'
      );
}


$('closeProduct').onclick =
    closeProduct;

$('productOverlay').onclick =
    closeProduct;

document.addEventListener('keydown', e => {
  if (e.key === 'Escape' && $('productPanel').classList.contains('open')) {
    closeProduct();
  }
});


function renderProductDetail() {

  const p =
      currentProduct;

  const prs =
      (p.presentaciones || []);

  const av =
      selectedPresentation
          ? availability(
              p,
              selectedPresentation
          )
          : {
            ok: false,
            label: 'No disponible'
          };
  const stockLimitNote = detailStockLimitReached && av.ok
      ? `<small class="detail-stock-note">Stock disponible: ${av.qty} unidades</small>`
      : '';

  $('productDetail').innerHTML = `
    <div class="detail-media">${imgHtml(p)}</div>
    <div class="detail-content">
      <div class="product-brand">${esc(p.marca || 'MYF Perfumes')}</div>
      <h2>${esc(p.nombre)}</h2>
      <div class="detail-facts"><span>${esc(p.categoria || 'Perfumer\u00eda')}</span><span>${esc(p.genero || 'UNISEX')}</span>${p.codigo ? `<span>C\u00f3digo ${esc(p.codigo)}</span>` : ''}</div>
      <p class="detail-description">${esc(p.descripcion || 'Una fragancia seleccionada para acompa\u00f1ar tu estilo.')}</p>
      <div class="notes-grid">
        <article><small>NOTAS DE SALIDA</small><p>${esc(p.notasSalida || 'Por descubrir')}</p></article>
        <article><small>NOTAS DE CORAZ&Oacute;N</small><p>${esc(p.notasCorazon || 'Por descubrir')}</p></article>
        <article><small>NOTAS DE FONDO</small><p>${esc(p.notasFondo || 'Por descubrir')}</p></article>
      </div>
      <h3 class="presentation-heading">Elige tu presentaci\u00f3n</h3>
      <div class="presentation-list">
        ${prs.map(pr => {
          const available = availability(p, pr);
          const selected = selectedPresentation && Number(selectedPresentation.id) === Number(pr.id);
          const label = pr.tipo === 'BOTELLA' ? 'Botella completa' : `Decant de ${Number(pr.volumenMl)} ml`;
          return `<button type="button" class="presentation-option ${selected ? 'selected' : ''} ${available.ok ? '' : 'disabled'}" data-pr="${pr.id}" ${available.ok ? '' : 'disabled'}><span><b>${esc(label)}</b><small>${Number(pr.volumenMl)} ml</small></span><strong>${money(pr.precio)}</strong></button>`;
        }).join('')}
      </div>
      <div class="detail-buy">
        <div class="detail-quantity-control"><div class="qty-box"><button id="detailMinus" type="button" aria-label="Restar">&#8722;</button><b id="detailQty">${detailQty}</b><button id="detailPlus" type="button" aria-label="Sumar">+</button></div>${stockLimitNote}</div>
        <button class="btn primary" id="addDetailCart" type="button" ${av.ok ? '' : 'disabled'}>A\u00f1adir al carrito &middot; ${selectedPresentation ? money(Number(selectedPresentation.precio) * detailQty) : ''}</button>
      </div>
    </div>
  `;




  document
      .querySelectorAll('[data-pr]')
      .forEach(x => {

        x.onclick = () => {

          const pr =
              prs.find(
                  y =>
                      Number(y.id) ===
                      Number(x.dataset.pr)
              );

          if (
              pr &&
              availability(p, pr).ok
          ) {

            selectedPresentation =
                pr;

            detailQty = 1;
            detailStockLimitReached = false;

            renderProductDetail();
          }
        };
      });


  $('detailMinus').onclick = () => {

    detailQty =
        Math.max(
            1,
            detailQty - 1
        );
    detailStockLimitReached = false;

    renderProductDetail();
  };


  $('detailPlus').onclick = () => {

    if (selectedPresentation) {

      const a =
          availability(
              p,
              selectedPresentation
          );

      if (detailQty >= a.qty) {
        detailStockLimitReached = true;
        renderProductDetail();
        return;
      }
      detailQty++;
      detailStockLimitReached = detailQty >= a.qty;
    }

    renderProductDetail();
  };


  $('addDetailCart').onclick =
      () =>
          addToCart(
              p,
              selectedPresentation,
              detailQty
          );
}


// ======================================================
// CARRITO
// ======================================================

function addToCart(p, pr, qty) {

  if (!pr) return;

  const av =
      availability(p, pr);
  if (!av.ok) {
    toast('Esta presentación está agotada.');
    return;
  }

  const existing =
      cart.find(
          x =>
              Number(x.presentacionId) ===
              Number(pr.id)
      );

  const newQty =
      (existing?.cantidad || 0) +
      qty;

  if (newQty > av.qty) {

    toast(
        `Solo hay disponibilidad para ${av.qty} unidad(es) de esta presentación.`
    );

    return;
  }

  if (existing) {

    existing.cantidad =
        newQty;

  } else {

    cart.push({

      productoId:
      p.id,

      presentacionId:
      pr.id,

      nombre:
      p.nombre,

      marca:
      p.marca,

      imagenUrl:
      p.imagenUrl,

      tipo:
      pr.tipo,

      volumenMl:
          Number(pr.volumenMl),

      precio:
          Number(pr.precio),

      cantidad:
      qty
    });
  }

  saveCart();
  renderCart();
  closeProduct();
  openCart();

  toast(
      'Producto agregado al carrito'
  );
}


function saveCart() {

  localStorage.setItem(
      'myf_cart',
      JSON.stringify(cart)
  );
}


function renderCart() {

  $('cartCount').textContent =
      cart.reduce(
          (a, x) =>
              a + x.cantidad,
          0
      );


  if (!cart.length) {

    $('cartItems').innerHTML =
        '<div class="empty-state" style="padding:40px 10px">Tu carrito está vacío.</div>';

  } else {

    $('cartItems').innerHTML =
        cart.map((x, i) => {
          const product = allProducts.find(item => Number(item.id) === Number(x.productoId));
          const presentation = product?.presentaciones?.find(item =>
            Number(item.id) === Number(x.presentacionId)
          );
          const available = product && presentation
              ? availability(product, presentation)
              : { qty: 0 };
          const exceedsStock = x.cantidad > available.qty;
          return `

                <div class="cart-row">

                    <div class="cart-thumb">

                        ${
            x.imagenUrl
                ? `<img src="${esc(assetUrl(x.imagenUrl))}">`
                : 'MYF'
        }

                    </div>

                    <div>

                        <h4>
                            ${esc(x.nombre)}
                        </h4>

                        <small>
                            ${
            x.tipo === 'BOTELLA'
                ? 'Botella'
                : 'Decant'
        }
                            ${x.volumenMl} ml
                            ·
                            ${money(x.precio)}
                        </small>
                        ${exceedsStock ? `<small class="cart-stock-warning">Stock actual: ${available.qty} disponible(s); ajusta la cantidad.</small>` : ''}

                        <div class="qty">

                            <button data-minus="${i}">
                                −
                            </button>

                            <span>
                                ${x.cantidad}
                            </span>

                            <button data-plus="${i}" ${x.cantidad >= available.qty ? 'disabled' : ''}>
                                +
                            </button>

                            <button
                                class="remove"
                                data-remove="${i}"
                            >
                                Eliminar
                            </button>

                        </div>

                    </div>

                    <b>
                        ${money(
            x.precio *
            x.cantidad
        )}
                    </b>

                </div>

            `;
        }).join('');
  }


  const total =
      cart.reduce(
          (a, x) =>
              a +
              x.precio *
              x.cantidad,
          0
      );


  $('cartSubtotal').textContent =
      money(total);

  $('cartTotal').textContent =
      money(total);

  $('checkoutTotal').textContent =
      money(total);


  document
      .querySelectorAll('[data-minus]')
      .forEach(b => {

        b.onclick = () =>
            changeQty(
                Number(b.dataset.minus),
                -1
            );
      });


  document
      .querySelectorAll('[data-plus]')
      .forEach(b => {

        b.onclick = () =>
            changeQty(
                Number(b.dataset.plus),
                1
            );
      });


  document
      .querySelectorAll('[data-remove]')
      .forEach(b => {

        b.onclick = () => {

          cart.splice(
              Number(b.dataset.remove),
              1
          );

          saveCart();
          renderCart();
        };
      });
}


function changeQty(i, d) {

  const x =
      cart[i];

  const p =
      allProducts.find(
          p =>
              Number(p.id) ===
              Number(x.productoId)
      );

  const pr =
      p?.presentaciones?.find(
          q =>
              Number(q.id) ===
              Number(x.presentacionId)
      );

  if (!p || !pr) return;

  const max =
      availability(p, pr).qty;

  if (d > 0 && max === 0) {
    toast('Esta presentación está agotada.');
    return;
  }

  if (d > 0 && x.cantidad >= max) {
    toast(`Stock disponible: ${max} unidad(es) de esta presentación.`);
    return;
  }

  x.cantidad =
      Math.max(
          1,
          Math.min(
              max,
              x.cantidad + d
          )
      );

  saveCart();
  renderCart();
}


function openCart() {

  renderCart();

  $('cartOverlay')
      .classList
      .add('open');

  $('cartPanel')
      .classList
      .add('open');

  $('cartPanel')
      .setAttribute(
          'aria-hidden',
          'false'
      );
}


function closeCart() {

  $('cartOverlay')
      .classList
      .remove('open');

  $('cartPanel')
      .classList
      .remove('open');

  $('cartPanel')
      .setAttribute(
          'aria-hidden',
          'true'
      );
}


$('openCart').onclick =
    openCart;

$('closeCart').onclick =
    closeCart;

$('cartOverlay').onclick =
    closeCart;


// ======================================================
// CHECKOUT
// ======================================================

$('checkoutButton').onclick = () => {

  if (!cart.length) {

    toast(
        'Tu carrito está vacío'
    );

    return;
  }

  if (!storeToken || !storeUser || !storeUser.roles?.includes('CLIENTE')) {
    toast('Inicia sesión como cliente para finalizar la compra.');
    openAccount();
    return;
  }

  closeCart();

  $('checkoutModal')
      .classList
      .add('open');

  $('checkoutModal')
      .setAttribute(
          'aria-hidden',
          'false'
      );

  renderCart();

  updateDeliveryFields();
  updatePaymentInfo();
};


$('closeCheckout').onclick = () => {

  $('checkoutModal')
      .classList
      .remove('open');

  $('checkoutModal')
      .setAttribute(
          'aria-hidden',
          'true'
      );
};


// ======================================================
// DELIVERY
// ======================================================

function updateDeliveryFields() {

  const deliverySelect =
      $('customerDelivery');

  const addressBox =
      $('deliveryAddressBox');

  const addressInput =
      $('customerAddress');

  if (!deliverySelect || !addressBox || !addressInput) {
    return;
  }

  deliverySelect.value = 'DELIVERY';
  addressBox.style.display = 'block';
  addressInput.required = true;
  if (!addressInput.value.trim() && storeUser?.direccion) {
    addressInput.value = storeUser.direccion;
  }
}


// ======================================================
// MÃ‰TODOS DE PAGO
// ======================================================

function updatePaymentInfo() {

    const paymentSelect = $('customerPayment');
    const deliverySelect = $('customerDelivery');
    const info = $('paymentInfo');

    const proofBox = $('paymentProofBox');
    const proofInput = $('paymentProof');
    const previewBox = $('paymentProofPreviewBox');
    const preview = $('paymentProofPreview');

    if (!paymentSelect || !deliverySelect || !info || !proofBox ||
        !proofInput || !previewBox || !preview) {
        return;
    }

    const metodo = paymentSelect.value;
    const tipoEntrega = deliverySelect.value;

    const total = cart.reduce(
        (suma, x) => suma + (x.precio * x.cantidad),
        0
    );


    // ======================================================
    // MOSTRAR / OCULTAR COMPROBANTE
    // ======================================================

    if (
        metodo === 'YAPE' ||
        metodo === 'PLIN' ||
        metodo === 'TRANSFERENCIA'
    ) {

        proofBox.style.display = 'block';

    } else {

        proofBox.style.display = 'none';

        proofInput.value = '';

        previewBox.style.display = 'none';

        preview.removeAttribute('src');
    }


    // ======================================================
    // YAPE
    // ======================================================

    if (metodo === 'YAPE') {

        info.innerHTML = `
      <div class="payment-message">

        <strong style="font-size:18px;">
          Pago con Yape
        </strong>

        <p>
          Envía el pago al siguiente número:
        </p>

        <div style="
          font-size:22px;
          font-weight:800;
          margin:10px 0;
        ">
          924 687 821
        </div>

        <div>
          Titular:
          <strong>Martin Cadiz</strong>
        </div>

        <div style="margin-top:12px;">
          Total a pagar:
          <strong>${money(total)}</strong>
        </div>

        <button
          type="button"
          class="btn"
          style="margin-top:12px;"
          onclick="copyPaymentData(
            '924687821',
            'Número de Yape copiado'
          )"
        >
          Copiar número
        </button>

        <p style="margin-top:14px;">
          <strong>
            Pago pendiente de verificación.
          </strong>
        </p>

        <small>
          Realiza el pago y adjunta tu comprobante debajo.
        </small>

      </div>
    `;


        // ======================================================
        // PLIN
        // ======================================================

    } else if (metodo === 'PLIN') {

        info.innerHTML = `
      <div class="payment-message">

        <strong style="font-size:18px;">
          Pago con Plin
        </strong>

        <p>
          Envía el pago al siguiente número:
        </p>

        <div style="
          font-size:22px;
          font-weight:800;
          margin:10px 0;
        ">
          924 687 821
        </div>

        <div>
          Titular:
          <strong>Martin Cadiz</strong>
        </div>

        <div style="margin-top:12px;">
          Total a pagar:
          <strong>${money(total)}</strong>
        </div>

        <button
          type="button"
          class="btn"
          style="margin-top:12px;"
          onclick="copyPaymentData(
            '924687821',
            'Número de Plin copiado'
          )"
        >
          Copiar número
        </button>

        <p style="margin-top:14px;">
          <strong>
            Pago pendiente de verificación.
          </strong>
        </p>

        <small>
          Realiza el pago y adjunta tu comprobante debajo.
        </small>

      </div>
    `;


        // ======================================================
        // TRANSFERENCIA BCP
        // ======================================================

    } else if (metodo === 'TRANSFERENCIA') {

        info.innerHTML = `
      <div class="payment-message">

        <strong style="font-size:18px;">
          Transferencia bancaria
        </strong>

        <p style="margin-bottom:6px;">
          Banco:
          <strong>BCP</strong>
        </p>

        <div>
          Titular:
          <strong>Martin Cadiz</strong>
        </div>

        <p style="margin-bottom:5px;">
          CCI:
        </p>

        <div style="
          font-size:18px;
          font-weight:800;
          word-break:break-all;
          margin-bottom:10px;
        ">
          00219110683805902857
        </div>

        <div style="margin-top:12px;">
          Total a pagar:
          <strong>${money(total)}</strong>
        </div>

        <button
          type="button"
          class="btn"
          style="margin-top:12px;"
          onclick="copyPaymentData(
            '00219110683805902857',
            'CCI copiado'
          )"
        >
          Copiar CCI
        </button>

        <p style="margin-top:14px;">
          <strong>
            Pago pendiente de verificación.
          </strong>
        </p>

        <small>
          Realiza la transferencia y adjunta tu comprobante debajo.
        </small>

      </div>
    `;


        // ======================================================
        // EFECTIVO
        // ======================================================

    } else {

        info.innerHTML = `
      <div class="payment-message">

        <strong style="font-size:18px;">
          Pago en efectivo
        </strong>

        <p>
          ${
            tipoEntrega === 'DELIVERY'
                ? 'Paga en efectivo al momento de recibir tu pedido.'
                : 'Paga en efectivo al momento de recoger tu pedido.'
        }
        </p>

        <div style="margin-top:10px;">
          Total a pagar:
          <strong>${money(total)}</strong>
        </div>

        <p style="margin-top:14px;">
          <small>
            El pago permanecerá pendiente hasta ser confirmado.
          </small>
        </p>

      </div>
    `;
    }

    info.style.display = 'block';
}


// ======================================================
// VISTA PREVIA DEL COMPROBANTE
// ======================================================

const paymentProofInput = $('paymentProof');
if (paymentProofInput) paymentProofInput.onchange = function () {

    const archivo = this.files[0];

    const previewBox =
        $('paymentProofPreviewBox');

    const preview =
        $('paymentProofPreview');

    if (!archivo) {

        previewBox.style.display =
            'none';

        preview.removeAttribute('src');

        return;
    }


    // Solo imágenes
    if (!archivo.type.startsWith('image/')) {

        toast(
            'El comprobante debe ser una imagen'
        );

        this.value = '';

        previewBox.style.display =
            'none';

        return;
    }


    // Máximo 5 MB
    if (archivo.size > 5 * 1024 * 1024) {

        toast(
            'La imagen no puede superar los 5 MB'
        );

        this.value = '';

        previewBox.style.display =
            'none';

        return;
    }


    preview.src =
        URL.createObjectURL(
            archivo
        );

    previewBox.style.display =
        'block';
};


// ======================================================
// COPIAR DATOS DE PAGO
// ======================================================

async function copyPaymentData(
    texto,
    mensaje
) {

    try {

        await navigator.clipboard.writeText(
            texto
        );

        toast(mensaje);

    } catch (e) {

        toast(
            'No se pudo copiar automáticamente'
        );
    }
}


const paymentSelect = $('customerPayment');
if (paymentSelect) {
    paymentSelect.onchange = updatePaymentInfo;
}


// ======================================================
// CONFIRMAR PEDIDO
// ======================================================

const checkoutForm = $('checkoutForm');
if (checkoutForm) checkoutForm.onsubmit = async e => {

    e.preventDefault();

    if (!cart.length) {
        return;
    }

    const paymentSelect = $('customerPayment');
    if (!paymentSelect) {
        toast('El formulario de compra está desactualizado. Recarga la página para continuar.');
        return;
    }

    const tipoEntrega = 'DELIVERY';

    const metodoPago =
        paymentSelect.value;

    const proofInput =
        document.getElementById('paymentProof');

    const comprobante =
        proofInput && proofInput.files.length > 0
            ? proofInput.files[0]
            : null;

    const requiereComprobante =
        metodoPago === 'YAPE' ||
        metodoPago === 'PLIN' ||
        metodoPago === 'TRANSFERENCIA';

    if (requiereComprobante && !comprobante) {

        $('checkoutMsg').textContent =
            'Debes adjuntar el comprobante de pago antes de confirmar el pedido.';

        return;
    }


    // ======================================================
    // VALIDAR DIRECCIÓN SI ES DELIVERY
    // ======================================================

    if (
        tipoEntrega === 'DELIVERY' &&
        !$('customerAddress').value.trim()
    ) {

        $('checkoutMsg').textContent =
            'Ingresa la dirección para realizar el delivery.';

        return;
    }


    // ======================================================
    // BOTÓN PROCESANDO
    // ======================================================

    const btn =
        $('confirmOrder');

    btn.disabled = true;

    btn.textContent =
        'Procesando...';

    $('checkoutMsg').textContent = '';


    try {

        // ======================================================
        // DATOS DEL PEDIDO
        // ======================================================

        const direccionEntrega =
            tipoEntrega === 'DELIVERY'
                ? $('customerAddress').value.trim()
                : null;

        const body = {

            descuento: 0,

            metodoPago:
            metodoPago,

            tipoEntrega:
            tipoEntrega,

            direccionEntrega:
            direccionEntrega,

            observacion:
            $('customerNotes').value,

            canal:
                'WEB',

            items:
                cart.map(x => ({

                    productoId:
                    x.productoId,

                    presentacionId:
                    x.presentacionId,

                    cantidad:
                    x.cantidad

                }))
        };


        // ======================================================
        // 1. CREAR PEDIDO
        // ======================================================

        const sale =
            await post(
                '/api/ventas/checkout',
                body
            );

        if (direccionEntrega && storeUser) {
            storeUser.direccion = direccionEntrega;
            localStorage.setItem('myf_store_user', JSON.stringify(storeUser));
        }


        // ======================================================
        // 2. SUBIR COMPROBANTE SI EXISTE
        // ======================================================

        let comprobanteSubido = false;
        let errorComprobante = false;

        if (
            comprobante &&
            (
                metodoPago === 'YAPE' ||
                metodoPago === 'PLIN' ||
                metodoPago === 'TRANSFERENCIA'
            )
        ) {

            const formData =
                new FormData();

            formData.append(
                'comprobante',
                comprobante
            );

            try {

                const respuesta =
                    await fetch(
                        API_BASE +
                        `/api/ventas/${sale.id}/comprobante`,
                        {
                            method: 'POST',
                            headers: { Authorization: `Bearer ${storeToken}` },
                            body: formData
                        }
                    );


                let datos = {};

                try {
                    datos =
                        await respuesta.json();
                } catch (e) {
                    datos = {};
                }


                if (!respuesta.ok) {

                    throw new Error(
                        datos.error ||
                        'No se pudo subir el comprobante'
                    );
                }

                comprobanteSubido = true;

            } catch (error) {

                console.error(
                    'Error al subir comprobante:',
                    error
                );

                errorComprobante = true;
            }
        }


        // ======================================================
        // 3. LIMPIAR CARRITO
        // ======================================================

        cart = [];

        saveCart();

        renderCart();


        // ======================================================
        // 4. LIMPIAR FORMULARIO
        // ======================================================

        $('checkoutForm').reset();

        $('paymentProofPreviewBox')
            .style.display = 'none';

        $('paymentProofPreview')
            .removeAttribute('src');

        updateDeliveryFields();

        updatePaymentInfo();


        // ======================================================
        // 5. CERRAR CHECKOUT
        // ======================================================

        $('checkoutModal')
            .classList
            .remove('open');

        $('checkoutModal')
            .setAttribute(
                'aria-hidden',
                'true'
            );


        // ======================================================
        // 6. MENSAJE FINAL
        // ======================================================

        if (errorComprobante) {

            toast(
                `Pedido ${sale.numeroVenta} registrado, pero no se pudo subir el comprobante`
            );

        } else if (comprobanteSubido) {

            toast(
                `Pedido ${sale.numeroVenta} registrado con comprobante`
            );

        } else {

            toast(
                `Pedido ${sale.numeroVenta} registrado correctamente`
            );
        }


        // ======================================================
        // 7. ACTUALIZAR CATÁLOGO
        // ======================================================

        await loadCatalog();


    } catch (err) {

        $('checkoutMsg').textContent =
            err.message;
          if (/stock|volumen insuficiente/i.test(err.message)) {
              await loadCatalog();
          }

    } finally {

        btn.disabled = false;

        btn.textContent =
            'Confirmar pedido';
    }
};

// ======================================================
// MENSAJES
// ======================================================

function toast(msg) {

    const t = $('toast');

    if (!t) {
        console.log(msg);
        return;
    }

    t.textContent = msg;

    t.classList.add('show');

    clearTimeout(window.__toast);

    window.__toast = setTimeout(
        () => t.classList.remove('show'),
        2800
    );
}

// ======================================================
// CUENTA DE CLIENTE (solo storefront)
// ======================================================

let storeToken = localStorage.getItem('myf_store_token');
let storeUser = null;
try {
  storeUser = JSON.parse(localStorage.getItem('myf_store_user') || 'null');
} catch {
  storeUser = null;
}

function renderStoreAccount() {
  const signedIn = isStoreSignedIn();
  $('accountForms').hidden = signedIn;
  $('accountSignedIn').hidden = !signedIn;
  $('accountTitle').textContent = signedIn ? 'Tu cuenta' : 'Mi cuenta';
  $('accountWelcome').textContent = signedIn
      ? `Hola, ${storeUser.nombre} ${storeUser.apellido}. Has iniciado sesi\u00f3n como cliente.`
      : '';
  $('openAccount').setAttribute('aria-label', signedIn ? `Menú de cuenta de ${storeUser.nombre}` : 'Iniciar sesión');
  $('openAccount').title = signedIn ? `Mi cuenta: ${storeUser.nombre}` : 'Iniciar sesión';
  $('accountMenu').hidden = true;
  $('openAccount').setAttribute('aria-expanded', 'false');
  if (signedIn) {
    const fullName = `${storeUser.nombre || ''} ${storeUser.apellido || ''}`.trim();
    if ($('customerName')) $('customerName').value = fullName;
    if ($('customerEmail')) $('customerEmail').value = storeUser.correo || '';
    if ($('customerAddress')) $('customerAddress').value = storeUser.direccion || '';
    $('profileFirstName').value = storeUser.nombre || '';
    $('profileLastName').value = storeUser.apellido || '';
    $('profileUsername').value = storeUser.usuario || '';
    $('profileDni').value = storeUser.dni || '';
    $('profileEmail').value = storeUser.correo || '';
    $('profilePhone').value = storeUser.telefono || '';
    $('profileAddress').value = storeUser.direccion || '';
  }
}

function isStoreSignedIn() {
  return Boolean(storeToken && storeUser && Array.isArray(storeUser.roles) && storeUser.roles.includes('CLIENTE'));
}

function openAccount() {
  if (isStoreSignedIn()) {
    const menu = $('accountMenu');
    menu.hidden = !menu.hidden;
    $('openAccount').setAttribute('aria-expanded', String(!menu.hidden));
    return;
  }
  renderStoreAccount();
  $('accountModal').classList.add('open');
  $('accountModal').setAttribute('aria-hidden', 'false');
}

function closeAccount() {
  $('accountModal').classList.remove('open');
  $('accountModal').setAttribute('aria-hidden', 'true');
}

function selectAccountForm(register) {
  $('clientLoginForm').hidden = register;
  $('clientRegisterForm').hidden = !register;
  $('showClientLogin').classList.toggle('active', !register);
  $('showClientRegister').classList.toggle('active', register);
}

function saveStoreSession(data) {
  updateStoreSession(data);
  renderStoreAccount();
  closeAccount();
  toast(`Bienvenido, ${storeUser.nombre}`);
}

function updateStoreSession(data) {
  if (!Array.isArray(data.roles) || !data.roles.includes('CLIENTE')) {
    throw new Error('Esta cuenta no tiene rol de cliente.');
  }
  storeToken = data.token;
  storeUser = {
    id: data.id,
    usuario: data.usuario,
    nombre: data.nombre,
    apellido: data.apellido,
    dni: data.dni,
    correo: data.correo,
    telefono: data.telefono,
    direccion: data.direccion,
    roles: data.roles
  };
  localStorage.setItem('myf_store_token', storeToken);
  localStorage.setItem('myf_store_user', JSON.stringify(storeUser));
}

function fillCustomerProfile(profile) {
  $('profileFirstName').value = profile?.nombre || '';
  $('profileLastName').value = profile?.apellido || '';
  $('profileDni').value = profile?.dni || '';
  $('profileEmail').value = profile?.correo || '';
  $('profilePhone').value = profile?.telefono || '';
  $('profileAddress').value = profile?.direccion || '';
  $('profileUsername').value = profile?.usuario || '';
}

function renderCustomerProfile(profile) {
  $('profileViewName').textContent = profile?.nombre || 'No registrado';
  $('profileViewLastName').textContent = profile?.apellido || 'No registrado';
  $('profileViewDni').textContent = profile?.dni || 'No registrado';
  $('profileViewEmail').textContent = profile?.correo || 'No registrado';
  $('profileViewPhone').textContent = profile?.telefono || 'No registrado';
  $('profileViewAddress').textContent = profile?.direccion || 'No registrada';
  $('profileViewUsername').textContent = profile?.usuario || 'No registrado';
}

function showProfilePanel(panel) {
  $('profileSummary').hidden = panel !== 'summary';
  $('profileForm').hidden = panel !== 'edit';
  $('profilePasswordForm').hidden = panel !== 'password';
}

async function loadCustomerProfile() {
  $('profileLoadMsg').textContent = '';
  try {
    const profile = await get('/api/clientes/mi-perfil');
    storeUser = { ...storeUser, ...profile, roles: profile.roles || storeUser.roles };
    localStorage.setItem('myf_store_user', JSON.stringify(storeUser));
    renderCustomerProfile(profile);
    renderStoreAccount();
  } catch (error) {
    $('profileLoadMsg').textContent = error.message;
  }
}

$('openAccount').onclick = openAccount;
$('closeAccount').onclick = closeAccount;
function openCustomerProfile() {
  if (!isStoreSignedIn()) {
    openAccount();
    return;
  }
  $('accountMenu').hidden = true;
  $('openAccount').setAttribute('aria-expanded', 'false');
  showProfilePanel('summary');
  fillCustomerProfile(storeUser);
  renderCustomerProfile(storeUser);
  renderStoreAccount();
  $('profileFormMsg').textContent = '';
  $('profileFormMsg').classList.remove('success');
  $('profilePasswordMsg').textContent = '';
  $('profilePasswordMsg').classList.remove('success');
  $('profileLoadMsg').textContent = '';
  $('profilePasswordForm').reset();
  $('profileConfirmPassword').value = '';
  $('profileModal').classList.add('open');
  $('profileModal').setAttribute('aria-hidden', 'false');
  loadCustomerProfile();
}
$('openProfileMenuItem').onclick = openCustomerProfile;
$('editProfileButton').onclick = () => {
  fillCustomerProfile(storeUser);
  $('profileConfirmPassword').value = '';
  $('profileFormMsg').textContent = '';
  $('profileFormMsg').classList.remove('success');
  showProfilePanel('edit');
};
$('changeProfilePasswordButton').onclick = () => {
  $('profilePasswordForm').reset();
  $('profilePasswordMsg').textContent = '';
  $('profilePasswordMsg').classList.remove('success');
  showProfilePanel('password');
};
$('cancelProfileEdit').onclick = () => {
  fillCustomerProfile(storeUser);
  $('profileConfirmPassword').value = '';
  $('profileFormMsg').textContent = '';
  showProfilePanel('summary');
};
$('cancelProfilePassword').onclick = () => {
  $('profilePasswordForm').reset();
  $('profilePasswordMsg').textContent = '';
  showProfilePanel('summary');
};
$('openPurchasesMenuItem').onclick = () => {
  $('accountMenu').hidden = true;
  $('openAccount').setAttribute('aria-expanded', 'false');
  $('purchasesModal').classList.add('open');
  $('purchasesModal').setAttribute('aria-hidden', 'false');
  loadCustomerOrders();
};
$('closeProfile').onclick = () => closeStoreModal('profileModal');
$('closePurchases').onclick = () => closeStoreModal('purchasesModal');
$('refreshPurchases').onclick = loadCustomerOrders;
$('profileModal').addEventListener('click', event => {
  if (event.target === $('profileModal')) closeStoreModal('profileModal');
});
$('purchasesModal').addEventListener('click', event => {
  if (event.target === $('purchasesModal')) closeStoreModal('purchasesModal');
});
$('accountModal').addEventListener('click', event => {
  if (event.target === $('accountModal')) closeAccount();
});
document.addEventListener('click', event => {
  if (!$('accountControl').contains(event.target)) {
    $('accountMenu').hidden = true;
    $('openAccount').setAttribute('aria-expanded', 'false');
  }
});
$('showClientLogin').onclick = () => selectAccountForm(false);
$('showClientRegister').onclick = () => selectAccountForm(true);

$('profileForm').onsubmit = async event => {
  event.preventDefault();
  $('profileFormMsg').textContent = '';
  $('profileFormMsg').classList.remove('success');
  try {
    const data = await put('/api/clientes/mi-perfil', {
      nombre: $('profileFirstName').value.trim(),
      apellido: $('profileLastName').value.trim(),
      dni: $('profileDni').value.trim(),
      correo: $('profileEmail').value.trim(),
      telefono: $('profilePhone').value.trim(),
      direccion: $('profileAddress').value.trim() || null,
      usuario: $('profileUsername').value.trim(),
      passwordConfirmacion: $('profileConfirmPassword').value
    });
    updateStoreSession(data);
    renderCustomerProfile(storeUser);
    renderStoreAccount();
    $('profileConfirmPassword').value = '';
    $('profileFormMsg').textContent = 'Tus datos se actualizaron correctamente.';
    $('profileFormMsg').classList.add('success');
    showProfilePanel('summary');
    toast('Perfil actualizado');
  } catch (error) {
    $('profileFormMsg').textContent = error.message;
  }
};

$('profilePasswordForm').onsubmit = async event => {
  event.preventDefault();
  $('profilePasswordMsg').textContent = '';
  $('profilePasswordMsg').classList.remove('success');
  const password = $('profileNewPassword').value;
  if (password !== $('profileConfirmNewPassword').value) {
    $('profilePasswordMsg').textContent = 'La nueva contraseña y su confirmación no coinciden.';
    return;
  }
  try {
    const result = await put('/api/clientes/mi-perfil/contrasena', {
      passwordActual: $('profileCurrentPassword').value,
      passwordNueva: password,
      confirmarPassword: $('profileConfirmNewPassword').value
    });
    $('profilePasswordForm').reset();
    $('profilePasswordMsg').textContent = result.mensaje || 'Contraseña actualizada correctamente.';
    $('profilePasswordMsg').classList.add('success');
    showProfilePanel('summary');
    toast('Contraseña actualizada');
  } catch (error) {
    $('profilePasswordMsg').textContent = error.message;
  }
};

$('clientLoginForm').onsubmit = async event => {
  event.preventDefault();
  $('clientLoginMsg').textContent = '';
  try {
    const data = await post('/api/auth/login/cliente', {
      usuario: $('clientUsername').value.trim(),
      password: $('clientPassword').value
    });
    saveStoreSession(data);
    $('clientLoginForm').reset();
  } catch (error) {
    $('clientLoginMsg').textContent = error.message;
  }
};

$('clientRegisterForm').onsubmit = async event => {
  event.preventDefault();
  $('clientRegisterMsg').textContent = '';
  try {
    const data = await post('/api/auth/register/cliente', {
      nombre: $('clientFirstName').value.trim(),
      apellido: $('clientLastName').value.trim(),
      dni: $('clientDni').value.trim(),
      correo: $('clientEmail').value.trim(),
      telefono: $('clientPhone').value.trim(),
      direccion: $('clientAddress').value.trim() || null,
      usuario: $('clientNewUsername').value.trim(),
      password: $('clientNewPassword').value
    });
    saveStoreSession(data);
    $('clientRegisterForm').reset();
  } catch (error) {
    $('clientRegisterMsg').textContent = error.message;
  }
};

$('clientLogout').onclick = () => {
  storeToken = null;
  storeUser = null;
  localStorage.removeItem('myf_store_token');
  localStorage.removeItem('myf_store_user');
  selectAccountForm(false);
  closeStoreModal('profileModal');
  closeStoreModal('purchasesModal');
  renderStoreAccount();
  toast('Has cerrado sesión');
};

function closeStoreModal(id) {
  const modal = $(id);
  modal.classList.remove('open');
  modal.setAttribute('aria-hidden', 'true');
  if (id === 'profileModal') {
    showProfilePanel('summary');
    $('profileForm').reset();
    $('profilePasswordForm').reset();
    $('profileConfirmPassword').value = '';
    $('profileFormMsg').textContent = '';
    $('profilePasswordMsg').textContent = '';
  }
}

function formatPurchaseDate(value) {
  let date;
  if (Array.isArray(value)) {
    date = new Date(value[0], (value[1] || 1) - 1, value[2] || 1, value[3] || 0, value[4] || 0, value[5] || 0);
  } else {
    date = new Date(value);
  }
  return Number.isNaN(date.getTime()) ? 'Fecha no disponible' : date.toLocaleString('es-PE');
}

async function loadCustomerOrders() {
  const list = $('customerOrdersList');
  list.innerHTML = '<p class="account-hint">Cargando tus pedidos...</p>';
  if (!isStoreSignedIn()) {
    list.innerHTML = '<p class="purchases-error">Inicia sesión para consultar tus compras.</p>';
    return;
  }
  try {
    const response = await get('/api/ventas/mis-pedidos');
    const orders = Array.isArray(response) ? response : [];
    list.innerHTML = orders.length
        ? `<div class="purchases-list">${orders.map(renderCustomerOrder).join('')}</div>`
        : '<p class="account-hint">Todavía no tienes compras registradas.</p>';
  } catch (error) {
    list.innerHTML = `<p class="purchases-error">No se pudieron cargar tus compras: ${esc(error.message)}</p>`;
  }
}

function renderCustomerOrder(sale) {
  const paid = String(sale.estadoPago || '').toUpperCase() === 'PAGADO';
  const items = (sale.detalles || []).map(item => `
    <li><span>${esc(item.nombreProducto)} · ${esc(item.tipoPresentacion)} (${Number(item.volumenMl || 0)} ml) × ${Number(item.cantidad || 0)}</span><b>${money(item.subtotal)}</b></li>
  `).join('');
  return `
    <article class="customer-order">
      <div class="customer-order-head">
        <div><h3>${esc(sale.numeroVenta || `Pedido #${sale.id}`)}</h3><time class="customer-order-date">${esc(formatPurchaseDate(sale.fechaVenta || sale.fechaCreacion))}</time></div>
        <span class="order-status">${esc(sale.estado || 'PENDIENTE')}</span>
      </div>
      <div class="customer-order-info">
        <div><b>Estado del pago</b>${esc(sale.estadoPago || 'PENDIENTE')}</div>
        <div><b>Método de pago</b>${esc(sale.metodoPago || '—')}</div>
        <div><b>Entrega</b>${esc(sale.tipoEntrega || 'DELIVERY')}</div>
        <div><b>Total</b>${money(sale.total)}</div>
      </div>
      <ul class="customer-order-items">${items || '<li>Detalle no disponible</li>'}</ul>
      <div class="customer-order-actions">
        ${paid
          ? `<button class="voucher-download" type="button" data-download-voucher="${Number(sale.id)}">Descargar voucher</button>`
          : '<span class="voucher-pending">El voucher estará disponible cuando se confirme el pago.</span>'}
      </div>
    </article>
  `;
}

$('customerOrdersList').addEventListener('click', event => {
  const button = event.target.closest('[data-download-voucher]');
  if (!button) return;
  const saleId = Number(button.dataset.downloadVoucher);
  get('/api/ventas/mis-pedidos')
      .then(orders => {
        const sale = Array.isArray(orders) ? orders.find(order => Number(order.id) === saleId) : null;
        if (!sale || String(sale.estadoPago || '').toUpperCase() !== 'PAGADO') {
          throw new Error('El voucher solo está disponible cuando el administrador confirma el pago.');
        }
        downloadPurchaseVoucher(sale);
      })
      .catch(error => toast(error.message));
});

function downloadPurchaseVoucher(sale) {
  const rows = (sale.detalles || []).map(item => `
    <tr>
      <td>${esc(item.nombreProducto)}<small>${esc(item.tipoPresentacion)} · ${Number(item.volumenMl || 0)} ml</small></td>
      <td>${Number(item.cantidad || 0)}</td>
      <td>${money(item.precioUnitario)}</td>
      <td>${money(item.subtotal)}</td>
    </tr>
  `).join('');
  const address = sale.direccionEntrega ? `<p><b>Dirección:</b> ${esc(sale.direccionEntrega)}</p>` : '';
  const html = `<!doctype html>
<html lang="es"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Voucher ${esc(sale.numeroVenta)}</title>
<style>
body{margin:0;padding:32px;background:#f4f0e9;color:#30251f;font:14px Arial,sans-serif}.voucher{max-width:720px;margin:auto;padding:36px;background:#fff;border:1px solid #e7d9ca}.top{display:flex;justify-content:space-between;gap:20px;border-bottom:2px solid #a77c5e;padding-bottom:20px}.brand{font:28px Georgia,serif}.paid{color:#3b7650;font-weight:bold;border:1px solid #3b7650;padding:8px 12px;align-self:start}h1{font:26px Georgia,serif;margin:26px 0 8px}p{line-height:1.6;margin:6px 0}table{width:100%;border-collapse:collapse;margin:24px 0}th,td{text-align:left;padding:12px 8px;border-bottom:1px solid #e7d9ca}th{font-size:11px;text-transform:uppercase;color:#776a5e}td small{display:block;margin-top:5px;color:#776a5e}.total{text-align:right;font-size:20px;border-top:2px solid #30251f;padding-top:16px}.actions{max-width:720px;margin:16px auto;text-align:right}.actions button{padding:11px 16px;background:#30251f;color:white;border:0;cursor:pointer}@media print{body{padding:0;background:white}.voucher{border:0}.actions{display:none}}
</style></head><body>
<main class="voucher">
  <div class="top"><div><div class="brand">MYF Perfumes</div><p>Voucher de compra</p></div><div class="paid">PAGO CONFIRMADO</div></div>
  <h1>Pedido ${esc(sale.numeroVenta || `#${sale.id}`)}</h1>
  <p><b>Fecha:</b> ${esc(formatPurchaseDate(sale.fechaVenta || sale.fechaCreacion))}</p>
  <p><b>Cliente:</b> ${esc(`${storeUser.nombre || ''} ${storeUser.apellido || ''}`.trim())}</p>
  <p><b>Método de pago:</b> ${esc(sale.metodoPago || '—')}</p>
  <p><b>Estado del pedido:</b> ${esc(sale.estado || 'PENDIENTE')}</p>
  <p><b>Entrega:</b> ${esc(sale.tipoEntrega || 'DELIVERY')}</p>${address}
  <table><thead><tr><th>Producto</th><th>Cant.</th><th>Precio</th><th>Subtotal</th></tr></thead><tbody>${rows}</tbody></table>
  <p><b>Subtotal:</b> ${money(sale.subtotal)}</p>
  <p><b>Descuento:</b> ${money(sale.descuento)}</p>
  <p class="total"><b>Total pagado: ${money(sale.total)}</b></p>
  <p>Gracias por tu compra en MYF Perfumes.</p>
</main><div class="actions"><button type="button" onclick="window.print()">Imprimir / Guardar como PDF</button></div></body></html>`;
  const blob = new Blob([html], { type: 'text/html;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  const filename = String(sale.numeroVenta || `pedido-${sale.id}`).replace(/[^a-z0-9_-]/gi, '-');
  link.href = url;
  link.download = `voucher-${filename}.html`;
  document.body.appendChild(link);
  link.click();
  link.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}

// ======================================================
// INICIAR
// ======================================================

updateDeliveryFields();
updatePaymentInfo();
renderStoreAccount();

loadCatalog();
renderCart();

