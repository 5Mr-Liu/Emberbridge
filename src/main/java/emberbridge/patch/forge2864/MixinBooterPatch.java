package emberbridge.patch.forge2864;

import java.lang.classfile.*;
import java.lang.classfile.instruction.ConstantInstruction;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;

final class MixinBooterPatch {
    private static final ClassDesc FIELD = ClassDesc.of("java.lang.reflect.Field");

    static void plugin(ClassBuilder builder, ClassElement element) {
        if (!(element instanceof MethodModel method) || !method.methodName().equalsString("injectSelfIntoAppClassLoader")
                || !method.methodType().equalsString("()V")) {
            builder.with(element);
            return;
        }
        builder.transformMethod(method, (m, e) -> {
            if (e instanceof CodeModel) {
                m.withCode(c -> {
                    c.invokestatic(ClassDesc.of("zone.rong.mixinbooter.util.Environment"), "inDev",
                            MethodTypeDesc.ofDescriptor("()Z"));
                    c.ifThen(Opcode.IFEQ, production -> production
                            .ldc(ClassDesc.of("zone.rong.mixinbooter.MixinBooterPlugin"))
                            .ldc(ClassDesc.of("net.minecraft.launchwrapper.Launch"))
                            .invokestatic(ClassDesc.of("emberbridge.bridge.MixinBooterClasspath"), "append",
                                    MethodTypeDesc.ofDescriptor("(Ljava/lang/Class;Ljava/lang/Class;)V")));
                    c.return_();
                });
            } else {
                m.with(e);
            }
        });
    }

    static void initPhaseTrigger(ClassBuilder builder, ClassElement element) {
        if (element instanceof MethodModel method && method.methodName().equalsString("install")) {
            builder.transformMethod(method, MethodTransform.transformingCode(
                    CodeTransform.ofStateful(SkipFinalModifierEdit::new)));
        } else if (element instanceof MethodModel method && method.methodName().equalsString("setStatic")) {
            builder.transformMethod(method, MethodTransform.transformingCode((code, instruction) -> {
                if (instruction instanceof InvokeInstruction call && call.owner().asSymbol().equals(FIELD)
                        && call.name().equalsString("set")) {
                    code.invokestatic(ClassDesc.of("emberbridge.bridge.HolderFields"), "setField",
                            MethodTypeDesc.ofDescriptor("(Ljava/lang/reflect/Field;Ljava/lang/Object;Ljava/lang/Object;)V"));
                } else {
                    code.with(instruction);
                }
            }));
        } else {
            builder.with(element);
        }
    }

    // 11.18 clears FINAL on a reflected Field immediately before reading the logger.
    // Its setStatic method uses the bridge for both installing and restoring the proxy.
    static final class SkipFinalModifierEdit implements CodeTransform {
        private boolean editingModifiers;

        public void accept(CodeBuilder code, CodeElement element) {
            if (element instanceof ConstantInstruction constant && FIELD.equals(constant.constantValue())) {
                editingModifiers = true;
            } else if (editingModifiers && element instanceof Instruction) {
                if (element instanceof java.lang.classfile.instruction.StoreInstruction store && store.typeKind() == TypeKind.REFERENCE) {
                    // Preserve the slot referenced by the original LocalVariableTable.
                    code.aconst_null().astore(store.slot());
                } else if (element instanceof InvokeInstruction call && call.owner().asSymbol().equals(FIELD)
                        && call.name().equalsString("setInt")) {
                    editingModifiers = false;
                }
            } else {
                code.with(element);
            }
        }
    }
}
