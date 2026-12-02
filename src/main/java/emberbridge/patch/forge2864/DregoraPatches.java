package emberbridge.patch.forge2864;

import java.lang.classfile.*;
import java.lang.classfile.instruction.ConstantInstruction;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;

final class DregoraPatches {
    static final class ModDirectorLookup implements CodeTransform {
        private boolean append;
        public void accept(CodeBuilder c, CodeElement e) {
            if (e instanceof ConstantInstruction k && "addURL".equals(k.constantValue())) append = true;
            if (append && e instanceof InvokeInstruction i && i.name().equalsString("getMethod")) {
                // Replace the original reflective method with the bridge method. The existing
                // unreflect and invoke paths still pass the actual parent loader and URL.
                c.pop2().pop2().ldc(ClassDesc.of("emberbridge.bridge.LauncherClasspath")).ldc("appendURL")
                        .iconst_2().anewarray(ClassDesc.of("java.lang.Class"))
                        .dup().iconst_0().ldc(ClassDesc.of("java.lang.ClassLoader")).aastore()
                        .dup().iconst_1().ldc(ClassDesc.of("java.net.URL")).aastore()
                        .invokevirtual(ClassDesc.of("java.lang.Class"), "getMethod", MethodTypeDesc.ofDescriptor(
                                "(Ljava/lang/String;[Ljava/lang/Class;)Ljava/lang/reflect/Method;"));
                append = false;
            } else c.with(e);
        }
    }

    static final class EpicSiegeFields implements CodeTransform {
        private String endCall;
        public void accept(CodeBuilder c, CodeElement e) {
            if (endCall != null && e instanceof Instruction) {
                if (e instanceof InvokeInstruction i && i.owner().asInternalName().equals("java/lang/reflect/Field")
                        && i.name().equalsString(endCall)) endCall = null;
            } else if (e instanceof ConstantInstruction k && ClassDesc.of("java.lang.reflect.Field").equals(k.constantValue())) {
                c.nop(); // Keep the existing try range.
                endCall = "setAccessible";
            } else if (e instanceof java.lang.classfile.instruction.FieldInstruction f && f.opcode() == Opcode.GETSTATIC
                    && f.name().equalsString("f_modifiers")) {
                endCall = "set";
            } else c.with(e);
        }
    }

    static final class DefinedPackages implements CodeTransform {
        private boolean replace;
        public void accept(CodeBuilder c, CodeElement e) {
            if (e instanceof ConstantInstruction k && ClassDesc.of("java.lang.ClassLoader").equals(k.constantValue())) {
                replace = true;
            } else if (replace && e instanceof Instruction) {
                if (e instanceof InvokeInstruction i && i.owner().asInternalName().equals("java/lang/reflect/Field")
                        && i.name().equalsString("get")) {
                    c.getstatic(ClassDesc.of("net.minecraft.launchwrapper.Launch"), "classLoader",
                            ClassDesc.of("net.minecraft.launchwrapper.LaunchClassLoader"))
                            .invokestatic(ClassDesc.of("emberbridge.bridge.LauncherClasspath"), "definedPackages",
                            MethodTypeDesc.ofDescriptor("(Ljava/lang/ClassLoader;)Ljava/util/Map;"));
                    replace = false;
                }
            } else c.with(e);
        }
    }

    static final class LaunchLookup implements CodeTransform {
        private boolean replacing;
        public void accept(CodeBuilder c, CodeElement e) {
            if (e instanceof ConstantInstruction k && ClassDesc.of("java.lang.invoke.MethodHandles$Lookup").equals(k.constantValue())) {
                replacing = true;
            } else if (replacing && e instanceof Instruction) {
                if (e instanceof java.lang.classfile.instruction.StoreInstruction s) c.aconst_null().astore(s.slot());
                if (e instanceof InvokeInstruction i && i.name().equalsString("in")) {
                    ClassDesc handles = ClassDesc.of("java.lang.invoke.MethodHandles");
                    c.aload(0).invokestatic(handles, "lookup", MethodTypeDesc.ofDescriptor("()Ljava/lang/invoke/MethodHandles$Lookup;"))
                            .invokestatic(handles, "privateLookupIn", MethodTypeDesc.ofDescriptor(
                                    "(Ljava/lang/Class;Ljava/lang/invoke/MethodHandles$Lookup;)Ljava/lang/invoke/MethodHandles$Lookup;"));
                    replacing = false;
                }
            } else c.with(e);
        }
    }

    static final class MixinMetadata implements CodeTransform {
        public void atStart(CodeBuilder c) {
            c.aload(1).aload(2).invokestatic(ClassDesc.of("org.spongepowered.asm.util.asm.ASM"),
                    "getMaxSupportedClassVersionMajor", MethodTypeDesc.ofDescriptor("()I"))
                    .invokestatic(ClassDesc.of("emberbridge.bridge.JdkMetadata"), "forReader",
                            MethodTypeDesc.ofDescriptor("(Ljava/lang/String;[BI)[B")).astore(2);
        }
        public void accept(CodeBuilder c, CodeElement e) { c.with(e); }
    }
}
