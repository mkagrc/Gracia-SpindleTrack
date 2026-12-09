package com.spindletrack.auth;

import com.spindletrack.common.util.ShopDocumentPolicy;
import com.spindletrack.common.model.ShopDocumentCategory;
import com.spindletrack.common.dto.ShopDocumentMetadata;
import com.spindletrack.common.util.ShopDocumentValidator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

class ShopDocumentPolicyTest {
    private final ShopDocumentPolicy policy = new ShopDocumentPolicy(new ShopDocumentValidator());

    @Test
    void initialRegistrationRequiresAtLeastOneDocument() {
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class, () -> policy.validateInitial(List.of(), List.of()));
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }

    @Test
    void initialRegistrationRequiresGovernmentIdAndBusinessPermit() {
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> policy.validateInitial(files(1), types("VALID_ID")));
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertEquals(2, policy.validateInitial(files(2), types("VALID_ID", "BUSINESS_PERMIT")).size());
    }

    @Test
    void initialRegistrationAllowsAtMostFiveNamedDocuments() {
        assertEquals(5, policy.validateInitial(files(5),
                types("VALID_ID", "BUSINESS_PERMIT", "DTI_SEC", "BIR_2303", "SHOP_PHOTO_OR_ADDRESS")).size());
        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> policy.validateInitial(
                files(6), types("VALID_ID", "BUSINESS_PERMIT", "DTI_SEC", "BIR_2303",
                        "SHOP_PHOTO_OR_ADDRESS", "VALID_ID")));
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }

    @Test
    void eachDocumentTypeCanOnlyBeUploadedOnceAndMustBeLabeled() {
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> policy.validateInitial(files(2), types("VALID_ID", "OTHER"))).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> policy.validateInitial(files(3), types("VALID_ID", "BUSINESS_PERMIT", "BUSINESS_PERMIT")))
                .getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> policy.validateInitial(files(2), types("VALID_ID"))).getStatusCode());
    }

    @Test
    void rejectedShopCanResubmitUsingExistingDocumentsOrAdditionalUploads() {
        List<ShopDocumentMetadata> existing = List.of(document("id", "VALID_ID"), document("permit", "BUSINESS_PERMIT"));
        assertEquals(0, policy.validateResubmission("REJECTED", existing, List.of(), List.of()).size());
        assertEquals(1, policy.validateResubmission("REJECTED", existing, files(1), types("SHOP_PHOTO_OR_ADDRESS")).size());
    }

    @Test
    void resubmissionMustRetainBothRequiredDocumentsAndCannotExceedFive() {
        List<ShopDocumentMetadata> existing = List.of(document("id", "VALID_ID"), document("permit", "BUSINESS_PERMIT"));
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> policy.validateResubmission("REJECTED", List.of(), List.of(), List.of())).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> policy.validateResubmission("REJECTED", List.of(document("id", "VALID_ID")),
                        files(1), types("DTI_SEC"))).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> policy.validateResubmission("REJECTED",
                        List.of(document("id", "VALID_ID"), document("permit", "BUSINESS_PERMIT"),
                                document("a", "DTI_SEC"), document("b", "BIR_2303")),
                        files(2), types("SHOP_PHOTO_OR_ADDRESS", "OTHER"))).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> policy.validateResubmission("REJECTED", existing, files(4),
                        types("DTI_SEC", "BIR_2303", "SHOP_PHOTO_OR_ADDRESS", "VALID_ID"))).getStatusCode());
    }

    @Test
    void onlyRejectedOrChangeRequestedRegistrationsCanBeEdited() {
        for (String status : List.of("PENDING", "ACTIVE", "DEACTIVATED", "WITHDRAWN")) {
            assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                    () -> policy.validateResubmission(status, List.of(), List.of(), List.of())).getStatusCode());
            assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                    () -> policy.requireRejectedForDocumentEdit(status)).getStatusCode());
        }
    }

    @Test
    void replacementKeepsTheExistingDocumentType() {
        assertEquals(ShopDocumentCategory.BUSINESS_PERMIT, policy.validateReplacement(
                document("permit", "BUSINESS_PERMIT"), files(1).get(0), "BUSINESS_PERMIT").category());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> policy.validateReplacement(document("permit", "BUSINESS_PERMIT"), files(1).get(0),
                        "VALID_ID")).getStatusCode());
    }

    @Test
    void approvalRequiresLabeledGovernmentIdAndPermit() {
        policy.requireApprovalDocuments(
                List.of(document("id", "VALID_ID"), document("permit", "BUSINESS_PERMIT")));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> policy.requireApprovalDocuments(List.of(document("id", "VALID_ID")))).getStatusCode());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> policy.requireApprovalDocuments(List.of(document("legacy", "OTHER")))).getStatusCode());
    }

    private static ShopDocumentMetadata document(String id, String type) {
        return new ShopDocumentMetadata(id, type, id + ".pdf", "application/pdf", 20, LocalDateTime.now());
    }

    private static List<String> types(String... values) {
        return List.of(values);
    }

    private static List<MultipartFile> files(int count) {
        byte[] pdf = "%PDF-1.7".getBytes();
        return java.util.stream.IntStream.range(0, count)
                .<MultipartFile>mapToObj(index -> new MockMultipartFile(
                        "documents", "document-" + index + ".pdf", "application/pdf", pdf))
                .toList();
    }
}
