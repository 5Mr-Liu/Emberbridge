package emberbridge.bridge;

import java.lang.classfile.*;
import java.lang.classfile.attribute.*;

/** A declaration-only view of platform classes for legacy Mixin ClassInfo readers. */
public final class JdkMetadata {
    public static byte[] forReader(String name, byte[] bytes, int readerMajor) {
        if ((!name.startsWith("java.") && !name.startsWith("java/")) ||
                (((bytes[6] & 255) << 8) | (bytes[7] & 255)) <= readerMajor) return bytes;
        ClassFile cf = ClassFile.of(ClassFile.ConstantPoolSharingOption.NEW_POOL);
        ClassModel source = cf.parse(bytes);
        return cf.build(source.thisClass().asSymbol(), b -> {
            b.withVersion(52, 0).withFlags(source.flags().flagsMask());
            source.superclass().ifPresent(b::withSuperclass);
            b.withInterfaces(source.interfaces());
            for (ClassElement e : source) {
                if (e instanceof FieldModel f) b.with(f);
                else if (e instanceof MethodModel m)
                    b.transformMethod(m, (method, attr) -> { if (!(attr instanceof CodeModel)) method.with(attr); });
                else if (e instanceof SignatureAttribute || e instanceof InnerClassesAttribute
                        || e instanceof EnclosingMethodAttribute || e instanceof RuntimeVisibleAnnotationsAttribute
                        || e instanceof RuntimeInvisibleAnnotationsAttribute) b.with(e);
            }
        });
    }
}
