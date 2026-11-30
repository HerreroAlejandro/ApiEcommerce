import { useState } from 'react';
import { Link } from 'react-router';
import { safeUrl } from '../lib/format';

export function Icon({ name, size = 20, ...props }) {
  const paths = {
    bag: (
      <>
        <path d="M5 7h14l1 14H4L5 7Z" />
        <path d="M8 8V6a4 4 0 0 1 8 0v2" />
      </>
    ),
    search: (
      <>
        <circle cx="10.5" cy="10.5" r="6.5" />
        <path d="m16 16 5 5" />
      </>
    ),
    arrow: (
      <>
        <path d="M4 12h16m-6-6 6 6-6 6" />
      </>
    ),
    user: (
      <>
        <circle cx="12" cy="8" r="4" />
        <path d="M4 21a8 8 0 0 1 16 0" />
      </>
    ),
    box: (
      <>
        <path d="m12 3 9 5-9 5-9-5 9-5Zm-9 5v10l9 5 9-5V8M12 13v10M7.5 5.5l9 5" />
      </>
    ),
    download: (
      <>
        <path d="M12 3v12m-5-5 5 5 5-5M4 16v5h16v-5" />
      </>
    ),
    check: <path d="m5 12 4 4L20 5" />,
    close: <path d="m6 6 12 12M6 18 18 6" />,
    trash: (
      <>
        <path d="M3 6h18M9 6V3h6v3M5 6l1 15h12l1-15M10 10v7m4-7v7" />
      </>
    ),
    clock: (
      <>
        <circle cx="12" cy="12" r="9" />
        <path d="M12 7v5l3 2" />
      </>
    ),
    lock: (
      <>
        <rect x="5" y="10" width="14" height="11" rx="2" />
        <path d="M8 10V6a4 4 0 0 1 8 0v4" />
      </>
    ),
    filter: (
      <>
        <path d="M3 6h18M3 12h18M3 18h18" />
        <circle cx="8" cy="6" r="2" />
        <circle cx="16" cy="12" r="2" />
        <circle cx="9" cy="18" r="2" />
      </>
    ),
  };
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.6"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      {...props}
    >
      {paths[name] || paths.box}
    </svg>
  );
}

export function ProductImage({ src, name, type, className = '' }) {
  const [failed, setFailed] = useState(false);
  const url = safeUrl(src);
  return (
    <div className={`product-image ${className}`}>
      {url && !failed ? (
        <img
          src={url}
          alt={name}
          loading="lazy"
          referrerPolicy="no-referrer"
          onError={() => setFailed(true)}
        />
      ) : (
        <div className="image-fallback">
          <Icon name={type === 'DIGITAL' ? 'download' : 'box'} size={54} />
          <span>{type === 'DIGITAL' ? 'Producto digital' : 'Producto físico'}</span>
        </div>
      )}
    </div>
  );
}

export function ErrorMessage({ error }) {
  if (!error) return null;
  return (
    <div className="notice notice-error" role="alert">
      <strong>{error.message || 'Ocurrió un problema.'}</strong>
      {Object.keys(error.errors || {}).length > 0 && (
        <ul>
          {Object.entries(error.errors).map(([field, message]) => (
            <li key={field}>
              {field}: {message}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
export function SuccessMessage({ children }) {
  return children ? (
    <div className="notice notice-success" role="status">
      <Icon name="check" />
      {children}
    </div>
  ) : null;
}
export function Loading({ children = 'Cargando…' }) {
  return (
    <div className="loading" role="status">
      <span className="spinner" />
      {children}
    </div>
  );
}
export function EmptyState({ icon = 'bag', title, children, action }) {
  return (
    <div className="empty-state">
      <div className="empty-icon">
        <Icon name={icon} size={30} />
      </div>
      <h2>{title}</h2>
      <p>{children}</p>
      {action}
    </div>
  );
}
export function ResourceError({ error, retry }) {
  return (
    <div className="resource-error">
      <ErrorMessage error={error} />
      {retry && (
        <button className="button button-outline" onClick={retry}>
          Volver a intentar
        </button>
      )}
    </div>
  );
}
export function Field({ label, hint, ...props }) {
  return (
    <label className={`field ${props.className || ''}`}>
      <span>{label}</span>
      <input {...props} className="input" />
      {hint && <small>{hint}</small>}
    </label>
  );
}
export function PageTitle({ eyebrow, title, children, action }) {
  return (
    <div className="page-title">
      <div>
        {eyebrow && <span className="eyebrow">{eyebrow}</span>}
        <h1>{title}</h1>
        {children && <p>{children}</p>}
      </div>
      {action}
    </div>
  );
}
export function Pagination({ page, totalPages, onChange }) {
  if (totalPages <= 1) return null;
  return (
    <nav className="pagination" aria-label="Páginas de resultados">
      <button
        className="button button-outline"
        disabled={page <= 0}
        onClick={() => onChange(page - 1)}
      >
        Anterior
      </button>
      <span>
        Página {page + 1} de {totalPages}
      </span>
      <button
        className="button button-outline"
        disabled={page + 1 >= totalPages}
        onClick={() => onChange(page + 1)}
      >
        Siguiente
      </button>
    </nav>
  );
}
export function Breadcrumb({ label }) {
  return (
    <nav className="breadcrumb" aria-label="Ubicación">
      <Link to="/">Tienda</Link>
      <span>/</span>
      <span>{label}</span>
    </nav>
  );
}
