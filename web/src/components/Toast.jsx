import { useEffect, useRef } from 'react';
import { setShown } from '../lib/motion.js';

export default function Toast({ toast, onClose }) {
  const ref = useRef(null);
  const last = useRef(toast);
  if (toast) last.current = toast;
  const content = last.current;

  useEffect(() => { setShown(ref.current, !!toast, 24); }, [toast]);

  return (
    <div className="toast-region">
      <div className="toast" ref={ref} inert={!toast}>
        <span role="status">{toast?.text ?? content?.text}</span>
        {content?.action && <button type="button" onClick={() => { content.action.run(); onClose(); }}>{content.action.label}</button>}
      </div>
    </div>
  );
}
