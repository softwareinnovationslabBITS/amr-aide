import React, { act } from 'react';
import { test, expect, jest } from '@jest/globals';
import { configureStore } from '@reduxjs/toolkit';
import { Provider } from 'react-redux';
import { createRoot } from 'react-dom/client';
import DataManagementPage from './DataManagementPage';

jest.mock('../../../components/DatasetUploadPopup', () => ({
  __esModule: true,
  default: ({ open }: { open: boolean }) => open ? 'Upload wizard' : null,
}));

(globalThis as typeof globalThis & { IS_REACT_ACT_ENVIRONMENT: boolean }).IS_REACT_ACT_ENVIRONMENT = true;

test('opens the upload wizard before requesting a file', () => {
  const store = configureStore({
    reducer: {
      datasetUploads: (state = { uploads: [], isLoading: false, isUploading: false, pendingControls: {} }) => state,
    },
  });
  const container = document.createElement('div');
  document.body.appendChild(container);
  const root = createRoot(container);
  const picker = jest.spyOn(HTMLInputElement.prototype, 'click').mockImplementation(() => {});
  try {
    act(() => root.render(<Provider store={store}><DataManagementPage /></Provider>));
    expect(container.textContent).not.toContain('Upload wizard');
    const upload = Array.from(container.querySelectorAll('button')).find(button => button.textContent === 'Upload dataset')!;
    act(() => upload.click());
    expect(container.textContent).toContain('Upload wizard');
    expect(picker).not.toHaveBeenCalled();
  } finally {
    picker.mockRestore();
    act(() => root.unmount());
    container.remove();
  }
});
