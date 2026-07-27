package testsupport;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import org.junit.jupiter.api.Test;

class ZZDebugInternalResolutionTest extends AcceptanceTest {
    @Test
    void printResolution() {
        System.out.println("USER_DIR=" + System.getProperty("user.dir"));
        FileHandle fh = Gdx.files.internal("levels/fixture-level");
        System.out.println("ABS_PATH=" + fh.file().getAbsolutePath());
        System.out.println("RAW_FILE_EXISTS=" + fh.file().exists());
        System.out.println("EXISTS=" + fh.exists());
        FileHandle child = fh.child("solids.csv");
        System.out.println("CHILD_ABS_PATH=" + child.file().getAbsolutePath());
        System.out.println("CHILD_RAW_FILE_EXISTS=" + child.file().exists());
        System.out.println("CHILD_EXISTS=" + child.exists());
        try {
            System.out.println("CHILD_CONTENT=[" + child.readString() + "]");
        } catch (Exception e) {
            System.out.println("CHILD_READ_EXCEPTION=" + e);
        }
    }
}
