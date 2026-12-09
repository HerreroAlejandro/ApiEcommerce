import { useCallback, useEffect, useState } from 'react';
import { api } from '../lib/api';
import { money } from '../lib/format';
import { ErrorMessage, Field, Loading, PageTitle, Pagination, SuccessMessage } from '../components/ui';

const blankProduct = {
  nameProduct: '',
  priceProduct: '',
  description: '',
  imageUrl: '',
  category: '',
  type: 'PHYSICAL',
  stockProduct: '0',
  downloadLink: '',
  license: '',
};

export function AdminProductsPage() {
  const [filters, setFilters] = useState({ name: '', category: '', type: '', active: '', inStock: '' });
  const [appliedFilters, setAppliedFilters] = useState({});
  const [page, setPage] = useState(0);
  const [result, setResult] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [message, setMessage] = useState('');
  const [editor, setEditor] = useState(null);
  const [action, setAction] = useState(null);
  const [busy, setBusy] = useState(false);
  const [categories, setCategories] = useState([]);
  const [newCategoryName, setNewCategoryName] = useState('');

  const loadProducts = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setResult(await api.adminProducts({ ...appliedFilters, page, size: 10, sort: 'idProduct,desc' }));
    } catch (problem) {
      setError(problem);
    } finally {
      setLoading(false);
    }
  }, [appliedFilters, page]);

  useEffect(() => { loadProducts(); }, [loadProducts]);

  const loadCategories = useCallback(async () => {
    try {
      setCategories(await api.adminCategories());
    } catch (problem) {
      setError(problem);
    }
  }, []);

  useEffect(() => { loadCategories(); }, [loadCategories]);

  async function addCategory(event) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const category = await api.createCategory(newCategoryName.trim());
      setNewCategoryName('');
      await loadCategories();
      setEditor((current) => current
        ? { ...current, data: { ...current.data, category: category.name } }
        : current);
      setMessage(`Se agregó la categoría “${category.name}”.`);
    } catch (problem) {
      setError(problem);
    } finally {
      setBusy(false);
    }
  }

  async function toggleCategory(category) {
    setBusy(true);
    setError(null);
    try {
      await api.setCategoryActive(category.id, !category.active);
      await loadCategories();
      setMessage(category.active ? 'Categoría desactivada.' : 'Categoría activada.');
    } catch (problem) {
      setError(problem);
    } finally {
      setBusy(false);
    }
  }

  function applyFilters(event) {
    event.preventDefault();
    const values = Object.fromEntries(new FormData(event.currentTarget));
    setAppliedFilters(Object.fromEntries(Object.entries(values).filter(([, value]) => value !== '')));
    setPage(0);
  }

  function startCreate() {
    setError(null);
    setMessage('');
    setEditor({ id: null, data: { ...blankProduct }, originalData: { ...blankProduct } });
  }

  async function startEdit(productId) {
    setError(null);
    setMessage('');
    setBusy(true);
    try {
      const product = await api.adminProduct(productId);
      const data = Object.fromEntries(Object.entries(product).map(([key, value]) => [key, value ?? '']));
      setEditor({
        id: productId,
        data,
        originalData: { ...data },
      });
    } catch (problem) {
      setError(problem);
    } finally {
      setBusy(false);
    }
  }

  async function saveProduct(event) {
    event.preventDefault();
    const values = Object.fromEntries(new FormData(event.currentTarget));
    setBusy(true);
    setError(null);
    try {
      if (editor.id) {
        const editableFields = [
          'nameProduct',
          'description',
          'category',
          'imageUrl',
          'downloadLink',
          'license',
        ];
        const clearableFields = ['description', 'imageUrl', 'license'];
        const body = Object.fromEntries(
          Object.entries(values).filter(([key, value]) => {
            if (!editableFields.includes(key)) return false;
            const originalValue = String(editor.originalData[key] ?? '');
            return (
              value !== originalValue &&
              (value !== '' || clearableFields.includes(key))
            );
          }),
        );
        await api.updateProduct(editor.id, body);
        setMessage('Se actualizaron los datos del producto.');
      } else {
        const body = {
          nameProduct: values.nameProduct,
          priceProduct: Number(values.priceProduct),
          description: values.description,
          imageUrl: values.imageUrl,
          category: values.category,
          type: values.type,
          ...(values.type === 'PHYSICAL'
            ? { stockProduct: Number(values.stockProduct) }
            : { downloadLink: values.downloadLink, ...(values.license ? { license: values.license } : {}) }),
        };
        await api.createProduct(body);
        setMessage('Producto creado y activo en el catálogo.');
      }
      setEditor(null);
      await loadProducts();
    } catch (problem) {
      setError(problem);
    } finally {
      setBusy(false);
    }
  }

  async function submitAction(event) {
    event.preventDefault();
    const values = Object.fromEntries(new FormData(event.currentTarget));
    setBusy(true);
    setError(null);
    try {
      if (action.kind === 'price') await api.updateProductPrice(action.id, Number(values.value));
      if (action.kind === 'price-adjust') await api.adjustProductPrice(action.id, Number(values.value));
      if (action.kind === 'stock') await api.updateProductStock(action.id, Number(values.value));
      if (action.kind === 'stock-adjust') await api.adjustProductStock(action.id, Number(values.value));
      setMessage('La operación se aplicó correctamente.');
      setAction(null);
      await loadProducts();
    } catch (problem) {
      setError(problem);
    } finally {
      setBusy(false);
    }
  }

  async function toggleActive(product) {
    setBusy(true);
    setError(null);
    const active = !product.active;
    try {
      await api.setProductActive(product.idProduct, active);
      setResult((current) =>
        current
          ? {
              ...current,
              content: current.content.map((item) =>
                item.idProduct === product.idProduct ? { ...item, active } : item,
              ),
            }
          : current,
      );
      setMessage(product.active ? 'Producto desactivado.' : 'Producto activado.');
      await loadProducts();
    } catch (problem) {
      setError(problem);
    } finally {
      setBusy(false);
    }
  }

  async function removeProduct(product) {
    if (!window.confirm(`¿Eliminar “${product.nameProduct}”? Solo se podrá si no tiene referencias en ventas o carritos.`)) return;
    setBusy(true);
    setError(null);
    try {
      await api.deleteProduct(product.idProduct);
      setMessage('Producto eliminado.');
      await loadProducts();
    } catch (problem) {
      setError(problem);
    } finally {
      setBusy(false);
    }
  }

  const rows = result?.content || [];
  return (
    <div className="container section admin-products">
      <PageTitle eyebrow="Administración" title="Productos" action={<button className="button" onClick={startCreate}>Crear producto</button>}>
        Gestioná el catálogo, los precios, el stock y la disponibilidad.
      </PageTitle>
      <ErrorMessage error={error} />
      <SuccessMessage>{message}</SuccessMessage>

      <details className="panel admin-product-menu">
        <summary>Categorías</summary>
        <form className="admin-inline-form" onSubmit={addCategory}>
          <Field label="Nueva categoría" name="newCategoryName" value={newCategoryName} onChange={(event) => setNewCategoryName(event.target.value)} required maxLength={50} />
          <button className="button" disabled={busy || !newCategoryName.trim()}>Agregar</button>
        </form>
        {categories.length > 0 && (
          <ul className="admin-category-list">
            {categories.map((category) => (
              <li key={category.id}>
                <span>{category.name}</span>
                <span className={`admin-status ${category.active ? 'is-active' : ''}`}>{category.active ? 'Activa' : 'Desactivada'}</span>
                <button className="button button-outline button-small" disabled={busy} onClick={() => toggleCategory(category)}>
                  {category.active ? 'Desactivar' : 'Activar'}
                </button>
              </li>
            ))}
          </ul>
        )}
        <p className="muted admin-help">Las categorías con productos asignados no se pueden desactivar. Primero reasigná esos productos.</p>
      </details>

      {editor && (
        <section className="panel admin-editor">
          <div className="admin-panel-heading">
            <div><span className="eyebrow">{editor.id ? `Producto #${editor.id}` : 'Nuevo'}</span><h2>{editor.id ? 'Editar información' : 'Crear producto'}</h2></div>
            <button className="text-button" onClick={() => setEditor(null)}>Cerrar</button>
          </div>
          <form className="form-stack" onSubmit={saveProduct}>
            <div className="admin-form-grid">
              <Field label="Nombre" name="nameProduct" defaultValue={editor.data.nameProduct} required minLength={2} maxLength={30} />
              {!editor.id && <Field label="Precio (ARS)" name="priceProduct" type="number" min="0.01" step="0.01" defaultValue={editor.data.priceProduct} required />}
              <label className="field"><span>Categoría</span><select className="input" name="category" value={editor.data.category} onChange={(event) => setEditor({ ...editor, data: { ...editor.data, category: event.target.value } })} required><option value="">Elegí una categoría</option>{categories.filter((category) => category.active || category.name === editor.data.category).map((category) => <option key={category.id} value={category.name}>{category.name}{category.active ? '' : ' (desactivada)'}</option>)}</select></label>
              {!editor.id && <label className="field"><span>Tipo</span><select className="input" name="type" value={editor.data.type} onChange={(event) => setEditor({ ...editor, data: { ...editor.data, type: event.target.value } })}><option value="PHYSICAL">Físico</option><option value="DIGITAL">Digital</option></select></label>}
              <Field label="URL de imagen (opcional)" name="imageUrl" type={editor.id ? 'text' : 'url'} inputMode="url" placeholder="https://…" defaultValue={editor.data.imageUrl} maxLength={200} />
              <label className="field admin-span"><span>Descripción</span><textarea className="input admin-textarea" name="description" defaultValue={editor.data.description} maxLength={200} rows={3} /></label>
              {editor.data.type === 'PHYSICAL' ? (
                !editor.id && <Field label="Stock inicial" name="stockProduct" type="number" min="0" step="1" defaultValue={editor.data.stockProduct} required />
              ) : (
                <>
                  <Field label="Enlace de descarga" name="downloadLink" type={editor.id ? 'text' : 'url'} inputMode="url" placeholder="https://…" defaultValue={editor.data.downloadLink} required={!editor.id} maxLength={200} />
                  <Field label="Licencia (opcional)" name="license" defaultValue={editor.data.license} maxLength={50} />
                </>
              )}
            </div>
            <p className="muted admin-help">Los campos de descarga son privados y solo se muestran en esta pantalla administrativa.</p>
            <div className="admin-actions"><button className="button" disabled={busy}>{busy ? 'Guardando…' : editor.id ? 'Guardar información' : 'Crear producto'}</button><button type="button" className="button button-outline" onClick={() => setEditor(null)}>Cancelar</button></div>
          </form>
        </section>
      )}

      {action && (
        <section className="panel admin-editor">
          <div className="admin-panel-heading"><div><span className="eyebrow">{action.name}</span><h2>{action.productName}</h2></div><button className="text-button" onClick={() => setAction(null)}>Cerrar</button></div>
          <form className="admin-inline-form" onSubmit={submitAction}>
            <Field label={action.kind.includes('price') ? (action.kind === 'price-adjust' ? 'Variación porcentual (ej. 10 o -5)' : 'Nuevo precio (ARS)') : (action.kind === 'stock-adjust' ? 'Variación de unidades (ej. 5 o -2)' : 'Nuevo stock')} name="value" type="number" step={action.kind.includes('price') ? '0.01' : '1'} min={action.kind === 'price' ? '0.01' : undefined} required autoFocus />
            <button className="button" disabled={busy}>{busy ? 'Aplicando…' : 'Confirmar'}</button>
          </form>
        </section>
      )}

      <details className="panel admin-product-menu">
        <summary>Filtros{Object.values(appliedFilters).filter((value) => value !== '').length > 0 ? ' · Aplicados' : ''}</summary>
        <form className="admin-filters" onSubmit={applyFilters}>
        <Field label="Nombre" name="name" placeholder="Buscar producto" defaultValue={filters.name} />
        <label className="field"><span>Categoría</span><select className="input" name="category" defaultValue={filters.category}><option value="">Todas</option>{categories.map((category) => <option key={category.id} value={category.name}>{category.name}{category.active ? '' : ' (desactivada)'}</option>)}</select></label>
        <label className="field"><span>Tipo</span><select className="input" name="type" defaultValue={filters.type}><option value="">Todos</option><option value="PHYSICAL">Físico</option><option value="DIGITAL">Digital</option></select></label>
        <Field label="Precio mínimo" name="minPrice" type="number" min="0" step="0.01" placeholder="Desde" />
        <Field label="Precio máximo" name="maxPrice" type="number" min="0" step="0.01" placeholder="Hasta" />
        <label className="field"><span>Estado</span><select className="input" name="active" defaultValue={filters.active}><option value="">Todos</option><option value="true">Activos</option><option value="false">Desactivados</option></select></label>
        <label className="field"><span>Stock</span><select className="input" name="inStock" defaultValue={filters.inStock}><option value="">Cualquiera</option><option value="true">Con stock</option><option value="false">Sin stock</option></select></label>
        <div className="admin-actions"><button className="button button-small">Filtrar</button><button type="button" className="button button-outline button-small" onClick={(event) => { event.currentTarget.form.reset(); setFilters({ name: '', category: '', type: '', active: '', inStock: '' }); setAppliedFilters({}); setPage(0); }}>Limpiar</button></div>
        </form>
      </details>

      {loading ? <Loading>Cargando productos…</Loading> : rows.length === 0 ? <div className="panel admin-empty"><h2>No hay productos para mostrar</h2><p className="muted">Probá cambiar los filtros o creá un producto.</p></div> : (
        <div className="admin-product-list">
          {rows.map((product) => (
            <article className="panel admin-product" key={product.idProduct}>
              <div className="admin-product-main"><span className={`admin-status ${product.active ? 'is-active' : ''}`}>{product.active ? 'Activo' : 'Desactivado'}</span><span className="product-category">{product.type === 'DIGITAL' ? 'Digital' : 'Físico'} · {product.category}</span><h2>{product.nameProduct}</h2><div className="admin-product-meta"><strong>{money(product.priceProduct)}</strong>{product.type === 'PHYSICAL' && <span>Stock: {product.stockProduct ?? 0}</span>}<span>ID {product.idProduct}</span></div></div>
              <div className="admin-product-actions">
                <button className="button button-outline button-small" disabled={busy} onClick={() => startEdit(product.idProduct)}>Editar</button>
                <button className="button button-outline button-small" disabled={busy} onClick={() => setAction({ id: product.idProduct, productName: product.nameProduct, kind: 'price', name: 'Precio' })}>Precio</button>
                <button className="button button-outline button-small" disabled={busy} onClick={() => setAction({ id: product.idProduct, productName: product.nameProduct, kind: 'price-adjust', name: 'Ajustar precio' })}>Ajuste %</button>
                {product.type === 'PHYSICAL' && <><button className="button button-outline button-small" disabled={busy} onClick={() => setAction({ id: product.idProduct, productName: product.nameProduct, kind: 'stock', name: 'Stock' })}>Stock</button><button className="button button-outline button-small" disabled={busy} onClick={() => setAction({ id: product.idProduct, productName: product.nameProduct, kind: 'stock-adjust', name: 'Ajustar stock' })}>Ajuste stock</button></>}
                <button className="button button-outline button-small" disabled={busy} onClick={() => toggleActive(product)}>{product.active ? 'Desactivar' : 'Activar'}</button>
                <button className="text-button danger" disabled={busy} onClick={() => removeProduct(product)}>Eliminar</button>
              </div>
            </article>
          ))}
        </div>
      )}
      {result && <Pagination page={page} totalPages={result.totalPages || 0} onChange={setPage} />}
    </div>
  );
}
