(() => {
  const STORAGE_KEY = 'rovan-afiliados-links-v1';
  const sourceProducts = Array.isArray(window.ROVAN_AFFILIATE_PRODUCTS)
    ? window.ROVAN_AFFILIATE_PRODUCTS
    : [];

  const icons = {
    'Câmeras': '●',
    'DVR e kits CFTV': '▣',
    'Alarmes': '◉',
    'Campainhas e interfones': '⌂',
    'Fechaduras eletrônicas': '▥',
    'Movimentadores de portão': '↔',
    'Automação Wi‑Fi para portões': '⌁',
    'Ferramentas a bateria': '⚙',
    'Ferramentas manuais': '⌕'
  };

  const state = {
    category: 'Todos',
    query: '',
    sort: 'catalog',
    edit: false,
    links: loadLinks()
  };

  const elements = {
    categories: document.querySelector('#affiliateCategories'),
    count: document.querySelector('#affiliateCount'),
    grid: document.querySelector('#affiliateGrid'),
    empty: document.querySelector('#affiliateEmpty'),
    search: document.querySelector('#affiliateSearch'),
    sort: document.querySelector('#affiliateSort'),
    clear: document.querySelector('#clearAffiliateFilters'),
    editor: document.querySelector('#affiliateEditor'),
    backdrop: document.querySelector('#editorBackdrop'),
    editMode: document.querySelector('#editMode'),
    toast: document.querySelector('#affiliateToast')
  };

  function loadLinks() {
    try {
      return JSON.parse(localStorage.getItem(STORAGE_KEY) || '{}');
    } catch {
      return {};
    }
  }

  function currentUrl(product) {
    return state.links[product.id] || product.url || '#';
  }

  function money(value) {
    const amount = Number(value);
    if (!Number.isFinite(amount) || amount <= 0) return 'Preço a confirmar';
    return amount.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });
  }

  function safe(value, fallback = 'A confirmar') {
    return String(value || fallback);
  }

  function escapeHtml(value) {
    return String(value ?? '').replace(/[&<>'"]/g, character => ({
      '&': '&amp;', '<': '&lt;', '>': '&gt;', "'": '&#039;', '"': '&quot;'
    })[character]);
  }

  function categorySlug(category) {
    return category.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().replace(/[^a-z0-9]+/g, '-');
  }

  function categories() {
    const counts = sourceProducts.reduce((result, product) => {
      result[product.categoria] = (result[product.categoria] || 0) + 1;
      return result;
    }, {});
    return [['Todos', sourceProducts.length], ...Object.entries(counts)];
  }

  function renderCategories() {
    elements.categories.innerHTML = categories().map(([category, count]) => `
      <button type="button" class="${state.category === category ? 'active' : ''}" data-category="${escapeHtml(category)}">
        <b>${icons[category] || '✓'}</b>
        <span>${escapeHtml(category)}</span>
        <small>${count}</small>
      </button>
    `).join('');
  }

  function filteredProducts() {
    const query = state.query.trim().toLocaleLowerCase('pt-BR');
    const products = sourceProducts.filter(product => {
      const categoryMatches = state.category === 'Todos' || product.categoria === state.category;
      const haystack = [product.nome, product.marca, product.categoria, product.subcategoria, product.configuracao, product.uso]
        .join(' ')
        .toLocaleLowerCase('pt-BR');
      return categoryMatches && (!query || haystack.includes(query));
    });

    if (state.sort === 'price-asc') products.sort((a, b) => Number(a.preco || Infinity) - Number(b.preco || Infinity));
    if (state.sort === 'price-desc') products.sort((a, b) => Number(b.preco || 0) - Number(a.preco || 0));
    if (state.sort === 'name') products.sort((a, b) => a.nome.localeCompare(b.nome, 'pt-BR'));
    return products;
  }

  function statusClass(status) {
    const normalized = safe(status, '').toLocaleLowerCase('pt-BR');
    if (normalized.includes('pronto') || normalized.includes('verificado')) return 'ready';
    if (normalized.includes('revis')) return 'review';
    return 'pending';
  }

  function card(product) {
    const url = currentUrl(product);
    const invalidLink = product.status === 'Link sem anúncio';
    const imageMarkup = product.imagem
      ? `<img src="${escapeHtml(product.imagem)}" alt="${escapeHtml(product.nome)}" loading="lazy" referrerpolicy="no-referrer">`
      : `<div class="affiliate-no-product-image" role="img" aria-label="Este link não possui imagem de produto"><strong>SEM ANÚNCIO</strong><small>O link abre uma lista vazia</small></div>`;
    return `
      <article class="affiliate-product-card" data-id="${escapeHtml(product.id)}">
        <div class="affiliate-product-image category-${categorySlug(product.categoria)}">
          ${imageMarkup}
          <span>${escapeHtml(product.id)}</span>
        </div>
        <div class="affiliate-product-body">
          <div class="affiliate-card-meta">
            <span>${escapeHtml(product.categoria)}</span>
            <small class="affiliate-status ${statusClass(product.status)}">${escapeHtml(product.status)}</small>
          </div>
          <h3>${escapeHtml(product.nome)}</h3>
          <p class="affiliate-product-config">Dados lidos diretamente no link enviado em ${escapeHtml(product.dataConsulta)}.</p>
          <div class="affiliate-price"><small>${invalidLink ? 'Situação' : 'Preço exibido no anúncio'}</small><strong>${invalidLink ? 'Link sem produto' : money(product.preco)}</strong></div>
          <p class="affiliate-source-note">${invalidLink ? 'Este endereço leva para uma lista vazia do perfil ROVANJOO. Ele foi preservado sem inventar produto, preço ou imagem.' : 'Imagem, título e preço correspondem ao anúncio aberto pelo link original.'}</p>
          <label class="affiliate-link-editor" ${state.edit ? '' : 'hidden'}>
            <span>Link do produto</span>
            <input type="url" value="${escapeHtml(url)}" data-link-input="${escapeHtml(product.id)}">
            <button type="button" data-save-link="${escapeHtml(product.id)}">Salvar link</button>
          </label>
          <a class="button affiliate-product-link" href="${escapeHtml(url)}" target="_blank" rel="noopener noreferrer">${invalidLink ? 'Abrir link original' : 'Ver anúncio no Mercado Livre'} →</a>
          <small class="affiliate-disclaimer">Compra realizada diretamente no Mercado Livre. Confirme os dados no anúncio.</small>
        </div>
      </article>
    `;
  }

  function render() {
    renderCategories();
    const products = filteredProducts();
    elements.count.textContent = `${products.length} ${products.length === 1 ? 'item encontrado' : 'itens encontrados'}`;
    elements.grid.innerHTML = products.map(card).join('');
    elements.empty.hidden = products.length > 0;
  }

  function showToast(message) {
    elements.toast.textContent = message;
    elements.toast.classList.add('show');
    window.setTimeout(() => elements.toast.classList.remove('show'), 2400);
  }

  function openEditor(open) {
    elements.editor.classList.toggle('open', open);
    elements.editor.setAttribute('aria-hidden', String(!open));
    elements.backdrop.hidden = !open;
  }

  function saveLink(id) {
    const input = document.querySelector(`[data-link-input="${CSS.escape(id)}"]`);
    if (!input) return;
    const value = input.value.trim();
    if (!/^https:\/\//i.test(value)) {
      showToast('Use um link completo começando com https://');
      return;
    }
    state.links[id] = value;
    localStorage.setItem(STORAGE_KEY, JSON.stringify(state.links));
    render();
    showToast('Link salvo somente neste navegador.');
  }

  function exportData() {
    const data = sourceProducts.map(product => ({ ...product, url: currentUrl(product) }));
    const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
    const anchor = document.createElement('a');
    anchor.href = URL.createObjectURL(blob);
    anchor.download = `catalogo-rovan-71-itens-${new Date().toISOString().slice(0, 10)}.json`;
    anchor.click();
    URL.revokeObjectURL(anchor.href);
    showToast('Catálogo exportado em JSON.');
  }

  elements.categories.addEventListener('click', event => {
    const button = event.target.closest('[data-category]');
    if (!button) return;
    state.category = button.dataset.category;
    render();
  });
  elements.grid.addEventListener('click', event => {
    const button = event.target.closest('[data-save-link]');
    if (button) saveLink(button.dataset.saveLink);
  });
  elements.search.addEventListener('input', event => { state.query = event.target.value; render(); });
  elements.sort.addEventListener('change', event => { state.sort = event.target.value; render(); });
  elements.clear.addEventListener('click', () => {
    state.category = 'Todos'; state.query = ''; state.sort = 'catalog';
    elements.search.value = ''; elements.sort.value = 'catalog'; render();
  });
  document.querySelector('#toggleEditor').addEventListener('click', () => openEditor(true));
  document.querySelector('#closeEditor').addEventListener('click', () => openEditor(false));
  elements.backdrop.addEventListener('click', () => openEditor(false));
  elements.editMode.addEventListener('change', event => { state.edit = event.target.checked; render(); });
  document.querySelector('#exportAffiliateData').addEventListener('click', exportData);
  document.querySelector('#restoreAffiliateData').addEventListener('click', () => {
    localStorage.removeItem(STORAGE_KEY); state.links = {}; render(); showToast('Links originais restaurados.');
  });

  render();
})();
