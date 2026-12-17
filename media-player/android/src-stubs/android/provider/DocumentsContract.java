package android.provider;

import android.net.Uri;

/**
 * Compile-time stub for API 19/21 DocumentsContract APIs used by Playwave's
 * Storage Access Framework (SAF) Seal folder sync. Never dexed or packaged.
 */
public final class DocumentsContract {

    public static final class Document {
        public static final String COLUMN_DOCUMENT_ID = "document_id";
        public static final String COLUMN_MIME_TYPE = "mime_type";
        public static final String COLUMN_DISPLAY_NAME = "_display_name";
        public static final String COLUMN_LAST_MODIFIED = "last_modified";
        public static final String COLUMN_SIZE = "_size";
        public static final String MIME_TYPE_DIR = "vnd.android.document/directory";
    }

    public static String getTreeDocumentId(Uri documentUri) {
        throw new RuntimeException("Stub!");
    }

    public static Uri buildChildDocumentsUriUsingTree(Uri treeUri, String parentDocumentId) {
        throw new RuntimeException("Stub!");
    }

    public static Uri buildDocumentUriUsingTree(Uri treeUri, String documentId) {
        throw new RuntimeException("Stub!");
    }
}
