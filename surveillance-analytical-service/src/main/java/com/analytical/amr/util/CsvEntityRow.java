package com.analytical.amr.util;

import com.analytical.amr.entity.AntibioticResult;
import com.analytical.amr.entity.Isolate;
import com.analytical.amr.entity.IsolateGene;

import java.util.List;

/**
 * Parsed row payload containing isolate and linked child entities.
 */
public class CsvEntityRow {
    private final Isolate isolate;
    private final List<AntibioticResult> antibioticResults;
    private final List<IsolateGene> isolateGenes;

    public CsvEntityRow(Isolate isolate, List<AntibioticResult> antibioticResults, List<IsolateGene> isolateGenes) {
        this.isolate = isolate;
        this.antibioticResults = antibioticResults;
        this.isolateGenes = isolateGenes;

        if (this.isolate != null) {
            for (AntibioticResult result : this.antibioticResults) {
                result.setIsolate(this.isolate);
            }
            for (IsolateGene isolateGene : this.isolateGenes) {
                isolateGene.setIsolate(this.isolate);
            }
        }
    }

    public Isolate getIsolate() {
        return isolate;
    }

    public List<AntibioticResult> getAntibioticResults(Isolate savedIsolate) {
        for (AntibioticResult ab : antibioticResults) {
            ab.setIsolate(savedIsolate);
        }
        return antibioticResults;
    }

    public List<IsolateGene> getIsolateGenes(Isolate savedIsolate) {
        for (IsolateGene ig : isolateGenes) {
            ig.setIsolate(savedIsolate);
        }
        return isolateGenes;
    }
}
