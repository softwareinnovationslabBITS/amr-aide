// Author: vishrut.bhushan
// TypeScript interfaces for AI prediction workflows

/**
 * Types for AI prediction feature.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */

/** Supported prediction types. */
export type PredictionType = 'SURVEILLANCE' | 'GENOMIC' | 'CLINICAL';

/** Schema describing what a prediction type accepts and produces. */
export interface PredictionSchema {
  predictionType: PredictionType;
  inputFields: Record<string, string[]>;
  outputClasses: string[];
}

/** A single model's prediction result. */
export interface ModelPrediction {
  modelId: string;
  modelName: string;
  predictedClass: string;
  probabilities?: Record<string, number>;
}

/** Error from a model that failed during prediction. */
export interface ModelPredictionError {
  modelId: string;
  modelName: string;
  error: string;
}

/** Full prediction response from the inference service. */
export interface PredictionResponse {
  predictionType: PredictionType;
  input: Record<string, string>;
  predictions: ModelPrediction[];
  errors: ModelPredictionError[];
  activeModelCount: number;
  message?: string;
}

/** Payload sent to the prediction saga. */
export interface PredictionRequestPayload {
  predictionType: PredictionType;
  input: Record<string, string>;
}

/** Redux state for the prediction feature. */
export interface PredictionState {
  schema: PredictionSchema | null;
  isLoadingSchema: boolean;
  schemaError: string | null;

  result: PredictionResponse | null;
  isPredicting: boolean;
  predictionError: string | null;
}
