import emberbridge.bridge.PackedFrames;
import java.util.*;

public final class FrameProbe {
    public static void main(String[] args) {
        int[][] frame = {new int[1024], new int[256], null, new int[16]};
        Arrays.fill(frame[0], 512, 1024, 0xabcdeffe);
        Arrays.fill(frame[1], 0x14000000);
        PackedFrames staged = (PackedFrames) PackedFrames.stage(Collections.singletonList(frame));
        if (!Arrays.deepEquals(frame, staged.readOnly(0))) throw new AssertionError("upload");
        int[][] exposed = staged.get(0);
        if (!Arrays.deepEquals(frame, exposed)) throw new AssertionError("materialization");
        exposed[0][0] = 1234;
        if (staged.readOnly(0) != exposed || staged.get(0)[0][0] != 1234) throw new AssertionError("lost write");
        staged.clear();
        staged.add(frame);
        if (staged.size() != 1 || staged.get(0) != frame) throw new AssertionError("frame list");
        System.out.println("PASS mip pixels, stable mutable access and frame list reuse");
    }
}
