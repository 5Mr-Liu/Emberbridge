package emberbridge.patch.forge2864;

import java.lang.classfile.*;
import java.lang.constant.ClassDesc;
import java.lang.constant.ConstantDescs;

/** Forge retains control over enum discovery, array extension and its public API. */
final class EnumPatch {
    static void apply(ClassBuilder builder, ClassElement element) {
        if (!(element instanceof MethodModel m)) {
            builder.with(element);
            return;
        }
        String name = m.methodName().stringValue();
        ClassDesc helper = ClassDesc.of("emberbridge.bridge.EnumAccess");
        switch (name) {
            case "setup" -> builder.transformMethod(m, (b, e) -> {
                        if (e instanceof CodeModel) b.withCode(c -> c.iconst_1()
                                .putstatic(ClassDesc.of("net.minecraftforge.common.util.EnumHelper"), "isSetup", ConstantDescs.CD_boolean)
                                .return_());
                        else b.with(e);
                    });
            case "getConstructorAccessor", "makeEnum", "cleanEnumCache", "setFailsafeFieldValue" ->
                builder.transformMethod(m, (b, e) -> {
                    if (!(e instanceof CodeModel)) {
                        b.with(e);
                        return;
                    }
                    b.withCode(c -> {
                        int slot = 0;
                        for (ClassDesc param : m.methodTypeSymbol().parameterList()) {
                            TypeKind kind = TypeKind.from(param);
                            c.loadLocal(kind, slot);
                            slot += kind.slotSize();
                        }
                        if (name.equals("setFailsafeFieldValue")) {
                            c.invokestatic(ClassDesc.of("emberbridge.bridge.HolderFields"), "setField", m.methodTypeSymbol());
                        } else {
                            c.invokestatic(helper, name, m.methodTypeSymbol());
                        }
                        c.return_(TypeKind.from(m.methodTypeSymbol().returnType()));
                    });
                });
            default -> builder.with(m);
        }
    }
}
