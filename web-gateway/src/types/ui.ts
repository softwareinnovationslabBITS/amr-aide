// Author: vishrut.bhushan
// Reusable generic UI component type definitions

import type React from 'react';

/**
 * Column definition for the generic DataGrid component.
 *
 * @typeParam T - The row data type.
 */
export interface DataGridColumn<T> {
  /** The key from the row object to display in this column. */
  id: keyof T;
  /** Header label shown to the user. */
  label: string;
  align?: 'left' | 'center' | 'right';
  width?: string;
  /** Optional custom renderer for a cell value. */
  render?: (value: any, row: T) => React.ReactNode;
}

/** A single action button rendered in a DataGrid row. */
export interface DataGridAction {
  label: string;
  onClick: () => void;
  variant?: 'text' | 'outlined' | 'contained';
  color?: 'inherit' | 'primary' | 'secondary' | 'error' | 'warning' | 'info' | 'success';
  disabled?: boolean;
  icon?: React.ReactNode;
}
