import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { useAuth } from './AuthContext';
import { api } from '../lib/api';

const CartContext = createContext(null);

export function CartProvider({ children }) {
  const { user } = useAuth();
  const [cart, setCart] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [revision, setRevision] = useState(0);
  const refresh = useCallback(() => setRevision((value) => value + 1), []);
  useEffect(() => {
    setCart(null);
    setError(null);
    if (!user) {
      setLoading(false);
      return;
    }
    const controller = new AbortController();
    setLoading(true);
    api
      .cart(controller.signal)
      .then((value) => {
        if (!controller.signal.aborted) {
          setCart(value);
          setLoading(false);
        }
      })
      .catch((problem) => {
        if (!controller.signal.aborted) {
          setError(problem);
          setLoading(false);
        }
      });
    return () => controller.abort();
  }, [user, revision]);
  return (
    <CartContext.Provider
      value={{
        cart,
        loading,
        error,
        refresh,
        count: cart?.itemsCart?.reduce((sum, item) => sum + item.amountCartItem, 0) || 0,
      }}
    >
      {children}
    </CartContext.Provider>
  );
}

export function useCart() {
  return useContext(CartContext);
}
