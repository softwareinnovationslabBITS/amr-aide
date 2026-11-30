// Author: vishrut.bhushan
// Global TypeScript declarations for CSS modules and window extensions

declare module '*.css' {
  const content: { [className: string]: string };
  export default content;
}

declare module '*.module.css' {
  const content: { [className: string]: string };
  export default content;
}

// Declare store on window object
declare global {
  interface Window {
    store: import('./store').store;
  }
}

export {};
