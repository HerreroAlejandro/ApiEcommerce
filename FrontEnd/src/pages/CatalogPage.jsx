import { useCallback } from 'react';
import { Link, useSearchParams } from 'react-router';
import { api } from '../lib/api';
import { money } from '../lib/format';
import { useResource } from '../hooks/useResource';
import { EmptyState, Icon, Pagination, ProductImage, ResourceError } from '../components/ui';

function Hero({ name, onSearch }) {
  return (
    <section className="hero container">
      <div className="hero-copy">
        <span className="eyebrow">
          <span className="tiny-dot" /> Tu próxima buena elección
        </span>
        <h1>
          Encontrá eso
          <br />
          que va <em>con vos.</em>
        </h1>
        <p>
          Productos para tu día a día y nuevas ideas para descubrir. Explorá nuestra selección de
          físicos y digitales.
        </p>
        <form className="hero-product-search" role="search" onSubmit={onSearch}>
          <label className="search-field">
            <Icon name="search" />
            <input key={name} name="name" type="search" aria-label="Buscar por nombre del producto"
              placeholder="Buscá un producto por nombre" defaultValue={name} maxLength={30} />
          </label>
          <button className="button" type="submit">Buscar</button>
        </form>
        <div className="hero-note">
          <span className="overlap-icon">
            <Icon name="box" size={16} />
            <Icon name="download" size={16} />
          </span>
          Dos mundos. Una sola tienda.
        </div>
      </div>
      <div className="hero-art" aria-hidden="true">
        <span className="hero-orbit" />
        <div className="art-label">
          Un poco de todo.
          <br />
          <strong>Mucho para descubrir.</strong>
        </div>
        <div className="art-book">
          <span>
            IDEAS
            <br />
            QUE
            <br />
            INSPIRAN
            <span className="book-line" />
          </span>
          <i>UNA NUEVA PERSPECTIVA</i>
        </div>
        <div className="art-headphones">
          <div className="headband" />
          <span className="ear ear-left" />
          <span className="ear ear-right" />
        </div>
        <div className="art-digital">
          <Icon name="download" size={27} />
          <span>
            También digital<strong>Elegí. Descargá. Disfrutá.</strong>
          </span>
          <span className="digital-arrow">↗</span>
        </div>
        <span className="art-star">✳</span>
        <span className="art-caption">ENCONTRÁ TUS FAVORITOS</span>
      </div>
    </section>
  );
}

export function CatalogPage() {
  const [params, setParams] = useSearchParams();
  const key = params.toString();
  const pageValue = Number(params.get('page') || 0);
  const page = Number.isInteger(pageValue) && pageValue >= 0 ? pageValue : 0;
  const type = ['PHYSICAL', 'DIGITAL'].includes(params.get('type')) ? params.get('type') : '';
  const loadCategories = useCallback((signal) => api.categories(signal), []);
  const { data: categoryData } = useResource(loadCategories);
  const categories = categoryData || [];
  const load = useCallback(
    (signal) => {
      const values = Object.fromEntries(new URLSearchParams(key));
      return api.products(
        {
          name: values.name,
          category: values.category,
          type,
          minPrice: values.minPrice,
          maxPrice: values.maxPrice,
          inStock: values.inStock === 'true' ? true : undefined,
          sort: values.sort || 'idProduct,desc',
          page,
          size: 12,
        },
        signal,
      );
    },
    [key, page, type],
  );
  const { data, loading, error, reload } = useResource(load);
  function filter(event) {
    event.preventDefault();
    const values = Object.fromEntries(new FormData(event.currentTarget));
    change({ inStock: '', ...values, page: '' });
  }
  function clearFilters() {
    change({ type: '', category: '', minPrice: '', maxPrice: '', inStock: '', page: '' });
  }
  function search(event) {
    event.preventDefault();
    const name = new FormData(event.currentTarget).get('name').trim();
    change({ name, page: '' });
    document.getElementById('catalogo')?.scrollIntoView();
  }
  function change(values) {
    const next = new URLSearchParams(params);
    Object.entries(values).forEach(([k, v]) => (v === '' ? next.delete(k) : next.set(k, v)));
    setParams(next);
  }
  return (
    <>
      <Hero name={params.get('name') || ''} onSearch={search} />
      <section className="benefit-strip container" aria-label="Cómo comprar">
        <div>
          <Icon name="box" />
          <span>
            Productos físicos<strong>Para recibir donde estés</strong>
          </span>
        </div>
        <div>
          <Icon name="download" />
          <span>
            Productos digitales<strong>Accedé desde tus pedidos</strong>
          </span>
        </div>
        <div>
          <Icon name="lock" />
          <span>
            Pagos con Mercado Pago<strong>Elegí tu medio de pago</strong>
          </span>
        </div>
      </section>
      <section className="container catalog-section" id="catalogo">
        <div className="section-heading">
          <div>
            <span className="eyebrow">Elegí tu próximo favorito</span>
            <h2>Explorá la tienda</h2>
          </div>
          <span className="result-count" aria-live="polite">
            {loading
              ? 'Buscando productos…'
              : data
                ? `${data.totalElements} productos`
                : 'Catálogo'}
          </span>
        </div>
        <div className="catalog-layout">
          <aside className="catalog-sidebar" aria-label="Filtros del catálogo">
            <div className="catalog-sidebar-group">
              <h3>Tipo de producto</h3>
              <div className="catalog-tabs" role="group" aria-label="Tipo de producto">
                {[
                  ['', 'Todos los productos'],
                  ['PHYSICAL', 'Físicos'],
                  ['DIGITAL', 'Digitales'],
                ].map(([value, label]) => (
                  <button
                    key={value}
                    className={type === value ? 'tab active' : 'tab'}
                    aria-pressed={type === value}
                    onClick={() => change({ type: value, page: '0' })}
                  >
                    {label}
                  </button>
                ))}
              </div>
            </div>
            <form className="filters" onSubmit={filter} key={key}>
              <h3>Filtrar productos</h3>
              <select
                className="input category-filter"
                name="category"
                aria-label="Categoría"
                defaultValue={params.get('category') || ''}
              >
                <option value="">Todas las categorías</option>
                {categories.map((category) => (
                  <option key={category.id} value={category.name}>{category.name}</option>
                ))}
              </select>
              <div className="catalog-price-range">
                <input
                  className="input price-filter"
                  name="minPrice"
                  type="number"
                  min="0"
                  step="0.01"
                  aria-label="Precio mínimo"
                  placeholder="Desde $"
                  defaultValue={params.get('minPrice') || ''}
                />
                <input
                  className="input price-filter"
                  name="maxPrice"
                  type="number"
                  min="0"
                  step="0.01"
                  aria-label="Precio máximo"
                  placeholder="Hasta $"
                  defaultValue={params.get('maxPrice') || ''}
                />
              </div>
              <label className="check-field">
                <input
                  type="checkbox"
                  name="inStock"
                  value="true"
                  defaultChecked={params.get('inStock') === 'true'}
                />
                Disponibles
              </label>
              <button className="button button-small" type="submit">
                <Icon name="filter" size={16} />
                Aplicar filtros
              </button>
              <button className="text-button catalog-clear" type="button" onClick={clearFilters}>
                Limpiar filtros
              </button>
            </form>
          </aside>
          <div className="catalog-results">
            <div className="catalog-meta">
              <span>
                {type === 'DIGITAL'
                  ? 'Nuevas ideas, en formato digital.'
                  : type === 'PHYSICAL'
                    ? 'Objetos para acompañar tu día.'
                    : 'Hay algo para cada forma de elegir.'}
              </span>
              <label>
                Ordenar por{' '}
                <select
                  className="sort-select"
                  value={params.get('sort') || 'idProduct,desc'}
                  onChange={(event) => change({ sort: event.target.value, page: '0' })}
                >
                  <option value="idProduct,desc">Más recientes</option>
                  <option value="priceProduct,asc">Menor precio</option>
                  <option value="priceProduct,desc">Mayor precio</option>
                  <option value="nameProduct,asc">Nombre: A a Z</option>
                </select>
              </label>
            </div>
        {loading ? (
          <div className="product-grid" aria-label="Cargando productos" aria-busy="true">
            {Array.from({ length: 8 }, (_, index) => (
              <div className="product-skeleton" key={index}>
                <div />
                <span />
                <span />
              </div>
            ))}
          </div>
        ) : error ? (
          <ResourceError error={error} retry={reload} />
        ) : !data?.content?.length ? (
          <EmptyState icon="search" title="Todavía no encontramos productos">
            Probá con otros filtros o volvé a explorar el catálogo completo.
            <br />
            <button className="text-button" onClick={() => setParams({})}>
              Ver todos los productos
            </button>
          </EmptyState>
        ) : (
          <>
            <div className="product-grid">
              {data.content.map((product) => (
                <Link
                  className="product-card"
                  key={product.idProduct}
                  to={`/productos/${product.idProduct}`}
                >
                  <div className="card-image">
                    <ProductImage
                      src={product.imageUrl}
                      name={product.nameProduct}
                      type={product.type}
                    />
                    <span className="type-pill">
                      {product.type === 'DIGITAL' ? (
                        <>
                          <Icon name="download" size={12} />
                          Digital
                        </>
                      ) : (
                        'Físico'
                      )}
                    </span>
                    <span className="card-arrow">
                      <Icon name="arrow" />
                    </span>
                  </div>
                  <div className="product-card-body">
                    <span className="product-category">{product.category}</span>
                    <h3>{product.nameProduct}</h3>
                    <p>{money(product.priceProduct)}</p>
                  </div>
                </Link>
              ))}
            </div>
            <Pagination
              page={page}
              totalPages={data.totalPages}
              onChange={(value) => change({ page: String(value) })}
            />
          </>
            )}
          </div>
        </div>
      </section>
      <section className="catalog-bottom container">
        <Icon name="bag" size={32} />
        <div>
          <h2>Tu próxima elección empieza acá.</h2>
          <p>Guardá tus favoritos en el carrito y seguí tu compra desde tu cuenta.</p>
        </div>
        <Link className="button button-outline" to="/carrito">
          Ver mi carrito <Icon name="arrow" />
        </Link>
      </section>
    </>
  );
}
