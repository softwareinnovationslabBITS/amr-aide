import React, { useEffect, useRef, useState } from 'react';
import './DragScrollViewport.css';

type Props = { children: React.ReactNode; label: string; className?: string; onInteract?: () => void };

export default function DragScrollViewport({ children, label, className = '', onInteract }: Props) {
  const ref = useRef<HTMLDivElement>(null);
  const start = useRef({ x: 0, y: 0, left: 0, top: 0 });
  const [dragging, setDragging] = useState(false);

  useEffect(() => {
    const element = ref.current;
    if (!element) return;
    const wheel = (event: WheelEvent) => {
      if (event.ctrlKey) return;
      event.preventDefault();
      onInteract?.();
      const unit = event.deltaMode === 1 ? 16 : event.deltaMode === 2 ? window.innerHeight : 1;
      window.scrollBy(event.deltaX * unit, event.deltaY * unit);
    };
    element.addEventListener('wheel', wheel, { passive: false });
    return () => element.removeEventListener('wheel', wheel);
  }, [onInteract]);

  return <div ref={ref} className={`drag-scroll-viewport ${className} ${dragging ? 'is-dragging' : ''}`}
    role="region" aria-label={label} tabIndex={0}
    onScroll={() => onInteract?.()}
    onPointerDown={event => {
      if (event.button !== 0 || event.pointerType === 'touch') return;
      onInteract?.();
      const element = event.currentTarget;
      start.current = { x: event.clientX, y: event.clientY, left: element.scrollLeft, top: element.scrollTop };
      element.setPointerCapture(event.pointerId);
      setDragging(true);
    }}
    onPointerMove={event => {
      if (!dragging) return;
      event.currentTarget.scrollLeft = start.current.left - event.clientX + start.current.x;
      event.currentTarget.scrollTop = start.current.top - event.clientY + start.current.y;
    }}
    onPointerUp={() => setDragging(false)} onPointerCancel={() => setDragging(false)}
    onLostPointerCapture={() => setDragging(false)}>
    {children}
  </div>;
}
