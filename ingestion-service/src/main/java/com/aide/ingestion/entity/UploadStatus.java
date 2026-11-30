package com.aide.ingestion.entity;

public enum UploadStatus {
    Queued, Unzipping, Running, Refreshing, Paused, Processed, PartiallyProcessed, Failed, Cancelled, Deleted
}

