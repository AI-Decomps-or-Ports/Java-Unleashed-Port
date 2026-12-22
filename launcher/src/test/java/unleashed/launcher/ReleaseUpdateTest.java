package unleashed.launcher;

import org.junit.Test;

public class ReleaseUpdateTest {
    @Test public void metadataSelectionAndVersion() throws Exception { ReleaseUpdateChecks.metadata(); }
    @Test public void payloadIntegrityAndCancellation() throws Exception { ReleaseUpdateChecks.downloadChecks(); }
    @Test public void packageAndSignerMatch() throws Exception { ReleaseUpdateChecks.packageChecks(); }
    @Test public void trustedRedirects() throws Exception { ReleaseUpdateChecks.redirects(); }
    @Test public void pcWindowsAsset() throws Exception { ReleaseUpdateChecks.pcAssets(); }
}
