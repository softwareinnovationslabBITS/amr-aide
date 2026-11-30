package com.analytical.ehr.service;

/**
 * Runtime interrupt carrying control action and current checkpoint.
 */
public class EhrUploadControlInterruptException extends RuntimeException {
    private final String action;
    private final int checkpointRows;

    public EhrUploadControlInterruptException(String action, int checkpointRows) {
        super("Upload control interrupt: " + action);
        this.action = action;
        this.checkpointRows = checkpointRows;
    }

    public String getAction() {
        return action;
    }

    public int getCheckpointRows() {
        return checkpointRows;
    }
}
