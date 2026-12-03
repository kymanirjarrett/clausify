package com.clausify.contract;

import com.clausify.analysis.RiskLevel;
import java.time.Instant;

/**
 * A contract in API responses. Never includes the extracted text.
 *
 * @param overallScore the analysis's 0 to 100 score (FR-4: shown on the dashboard), or {@code null} until analyzed
 * @param riskLevel    the band for {@code overallScore}, or {@code null} until analyzed
 */
public record ContractSummaryResponse(
        Long id,
        String filename,
        long sizeBytes,
        int pageCount,
        ContractStatus status,
        Instant uploadedAt,
        Integer overallScore,
        RiskLevel riskLevel) {

    /** A summary without risk, for responses where the contract has no analysis yet (upload, retry). */
    static ContractSummaryResponse from(Contract contract) {
        return new ContractSummaryResponse(contract.getId(), contract.getOriginalFilename(), contract.getFileSizeBytes(),
                contract.getPageCount(), contract.getStatus(), contract.getUploadedAt(), null, null);
    }
}
