// Author: vishrut.bhushan
// Generic table component backed by MUI with configurable columns and row actions

import React from 'react';
import {
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Paper,
  Box,
  IconButton,
  Tooltip,
} from '@mui/material';
import MoreHorizIcon from '@mui/icons-material/MoreHoriz';
import type { DataGridColumn, DataGridAction } from '../types/ui';
import './DataGrid.css';
// Re-export for consumers still importing from this module
export type { DataGridColumn, DataGridAction } from '../types/ui';

interface DataGridProps<T> {
  columns: DataGridColumn<T>[];
  rows: T[];
  keyField: keyof T;
  isLoading?: boolean;
  actions?: (row: T) => DataGridAction[];
  onActionClick?: (action: string, row: T) => void;
  actionsWidth?: string;
}

/** Generic data table with configurable columns and row actions. */
const DataGrid = React.forwardRef<HTMLDivElement, DataGridProps<any>>(
  ({ columns, rows, keyField, isLoading = false, actions, actionsWidth = '200px' }, ref) => {
    if (!isLoading && rows.length === 0) {
      return null;
    }

    return (
      <Box ref={ref} className="data-grid-container">
        <TableContainer component={Paper} className="data-grid-paper">
          <Table stickyHeader aria-label="data grid table" className="data-grid-table">
            <TableHead>
              <TableRow>
                {columns.map((column) => (
                  <TableCell
                    key={String(column.id)}
                    align={column.align || 'left'}
                    className="data-grid-header-cell"
                    style={{ width: column.width }}
                  >
                    {column.label}
                  </TableCell>
                ))}
                {actions && (
                  <TableCell
                    align="center"
                    className="data-grid-header-cell data-grid-actions-header"
                    style={{ width: actionsWidth, minWidth: actionsWidth }}
                  >
                    Actions
                  </TableCell>
                )}
              </TableRow>
            </TableHead>
            <TableBody>
              {isLoading ? (
                <TableRow>
                  <TableCell
                    colSpan={columns.length + (actions ? 1 : 0)}
                    align="center"
                    className="data-grid-loading"
                  >
                    Loading...
                  </TableCell>
                </TableRow>
              ) : rows.length === 0 ? (
                <TableRow>
                  <TableCell
                    colSpan={columns.length + (actions ? 1 : 0)}
                    align="center"
                    className="data-grid-empty"
                  >
                    No data available
                  </TableCell>
                </TableRow>
              ) : (
                rows.map((row) => (
                  <TableRow key={String(row[keyField])} className="data-grid-row">
                    {columns.map((column) => (
                      <TableCell
                        key={String(column.id)}
                        align={column.align || 'left'}
                        className="data-grid-cell"
                      >
                        {column.render
                          ? column.render(row[column.id], row)
                          : String(row[column.id])}
                      </TableCell>
                    ))}
                    {actions && (
                      <TableCell
                        align="center"
                        className="data-grid-actions-cell"
                        style={{ width: actionsWidth, minWidth: actionsWidth }}
                      >
                        <Box className="data-grid-action-wrapper">
                          {actions(row).map((action, idx) => (
                            <Tooltip key={idx} title={action.label} placement="top" arrow>
                              <span>
                                <IconButton
                                  size="small"
                                  onClick={action.onClick}
                                  disabled={action.disabled || false}
                                  color={action.color || 'primary'}
                                  className="data-grid-action-icon"
                                >
                                  {action.icon || <MoreHorizIcon fontSize="small" />}
                                </IconButton>
                              </span>
                            </Tooltip>
                          ))}
                        </Box>
                      </TableCell>
                    )}
                  </TableRow>
                ))
              )}
            </TableBody>
          </Table>
        </TableContainer>
      </Box>
    );
  }
);

DataGrid.displayName = 'DataGrid';

export default DataGrid;
