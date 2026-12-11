import com.cjd.gxgalaxy.Catalogue;

/**
 * Checks the catalogue reading behind the update check:
 * listed app -> its entry; healthy catalogue without Gx
 * Galaxy -> no entry but still a catalogue (the normal state
 * until the app is published); non-catalogue body -> broken.
 */
public class CatalogueMain {

    private static int failures = 0;

    private static void check(String name, boolean ok) {
        System.out.println((ok ? "  OK   " : "  FAIL ") + name);
        if (!ok) failures++;
    }

    public static void main(String[] args) {
        String listed = "{\"apps\":["
                + "{\"package\":\"com.cjd.gxgalaxy\",\"versionCode\":7,"
                + "\"versionName\":\"0.7\",\"whatsNew\":\"New things\","
                + "\"downloadUrl\":\"https://example.com/gx.apk\","
                + "\"apkSizeBytes\":12345,\"sha256\":\"abc\"},"
                + "{\"package\":\"com.cjd.other\",\"versionCode\":1}]}";
        String unlisted = "{\"apps\":[{\"package\":\"com.cjd.other\","
                + "\"versionCode\":1}]}";

        check("a listed app reads as a catalogue",
                Catalogue.isCatalogue(listed));
        Catalogue.Entry e = Catalogue.entryFor(listed, "com.cjd.gxgalaxy");
        check("the entry is found for our package", e != null);
        check("entry fields survive", e != null && e.versionCode == 7
                && "0.7".equals(e.versionName)
                && "New things".equals(e.whatsNew)
                && "https://example.com/gx.apk".equals(e.downloadUrl)
                && e.apkSizeBytes == 12345 && "abc".equals(e.sha256));
        check("an unlisted app in a healthy catalogue: catalogue yes, entry no",
                Catalogue.isCatalogue(unlisted)
                        && Catalogue.entryFor(unlisted, "com.cjd.gxgalaxy") == null);
        check("garbage is not a catalogue",
                !Catalogue.isCatalogue("not json at all"));
        check("null is not a catalogue", !Catalogue.isCatalogue(null));

        if (failures > 0) {
            System.out.println(failures + " CATALOGUE CHECK(S) FAILED");
            System.exit(1);
        }
        System.out.println("CATALOGUE CHECKS PASSED");
    }
}
