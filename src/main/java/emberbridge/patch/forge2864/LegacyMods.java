package emberbridge.patch.forge2864;

import java.lang.classfile.*;
import java.lang.classfile.instruction.ConstantInstruction;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.classfile.instruction.FieldInstruction;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;

final class LegacyMods {
    static final ClassDesc HOLDER = ClassDesc.of("emberbridge.bridge.HolderFields");
    static final MethodTypeDesc SET_FIELD = MethodTypeDesc.ofDescriptor("(Ljava/lang/reflect/Field;Ljava/lang/Object;Ljava/lang/Object;)V");

    // Some client hooks look up Field.modifiers even when they only read the target field.
    // The original local is kept for the method's debug table.
    static final class SkipModifiersLookup implements CodeTransform {
        private boolean inLookup;
        public void accept(CodeBuilder c, CodeElement e) {
            if (e instanceof ConstantInstruction k && ClassDesc.of("java.lang.reflect.Field").equals(k.constantValue())) {
                inLookup = true;
            } else if (inLookup && e instanceof Instruction) {
                if (e instanceof java.lang.classfile.instruction.StoreInstruction s && s.typeKind() == TypeKind.REFERENCE) {
                    c.aconst_null().astore(s.slot());
                } else if (e instanceof InvokeInstruction i && i.name().equalsString("setAccessible")) {
                    inLookup = false;
                }
            } else c.with(e);
        }
    }

    static void writeAfterModifierEdit(CodeBuilder code, CodeElement e) {
        if (e instanceof InvokeInstruction i && i.owner().asInternalName().equals("java/lang/reflect/Field")
                && i.name().equalsString("setInt")) {
            // Drop the obsolete Field.modifiers write. setField handles the actual assignment below.
            code.pop2().pop();
        } else setField(code, e);
    }

    static void setField(CodeBuilder code, CodeElement element) {
        if (element instanceof InvokeInstruction call && call.owner().asInternalName().equals("java/lang/reflect/Field")
                && call.name().equalsString("set")) {
            code.invokestatic(HOLDER, "setField", SET_FIELD);
        } else {
            code.with(element);
        }
    }

    static void itemStackHolder(ClassBuilder builder, ClassElement element) {
        if (element instanceof MethodModel method && method.methodName().equalsString("makeWritable")) {
            makeWritable(builder, method);
        } else if (element instanceof MethodModel method && method.methodName().equalsString("apply")) {
            builder.transformMethod(method, MethodTransform.transformingCode(new ItemStackWrite()));
        } else {
            builder.with(element);
        }
    }

    static void makeWritable(ClassBuilder builder, MethodModel method) {
        builder.transformMethod(method, (m, e) -> {
            if (e instanceof CodeModel) m.withCode(c -> c.aload(0).invokestatic(HOLDER, "makeWritable",
                    MethodTypeDesc.ofDescriptor("(Ljava/lang/reflect/Field;)Ljava/lang/reflect/Field;")).pop().return_());
            else m.with(e);
        });
    }

    static final class ItemStackWrite implements CodeTransform {
        private boolean accessor;
        public void accept(CodeBuilder code, CodeElement element) {
            if (element instanceof FieldInstruction field && field.name().equalsString("newFieldAccessor")) {
                accessor = true;
                code.aload(0).getfield(ClassDesc.of("net.minecraftforge.fml.common.registry.ItemStackHolderRef"),
                        "field", ClassDesc.of("java.lang.reflect.Field")).aconst_null().aload(1)
                        .invokestatic(HOLDER, "setField", SET_FIELD);
            } else if (accessor && element instanceof Instruction instruction) {
                if (instruction.opcode() == Opcode.POP) accessor = false;
            } else {
                code.with(element);
            }
        }
    }

    // Forge's class writer emits one Object constructor and then the subscriber call.
    // Java 8 interface methods require class-file version 52 and an InterfaceMethodref.
    static final class EventWrapper implements CodeTransform {
        private boolean subscriber;
        private void interfaceFlag(CodeBuilder c) {
            c.aload(1).invokevirtual(ClassDesc.of("java.lang.reflect.Method"), "getDeclaringClass",
                    MethodTypeDesc.ofDescriptor("()Ljava/lang/Class;"))
                    .invokevirtual(ClassDesc.of("java.lang.Class"), "isInterface", MethodTypeDesc.ofDescriptor("()Z"));
        }
        public void accept(CodeBuilder c, CodeElement e) {
            if (e instanceof ConstantInstruction k && Integer.valueOf(50).equals(k.constantValue())) {
                c.bipush(52);
            } else if (e instanceof ConstantInstruction k && Integer.valueOf(182).equals(k.constantValue())) {
                interfaceFlag(c);
                c.ifThenElse(t -> t.sipush(185), f -> f.sipush(182));
            } else if (e instanceof InvokeInstruction i && i.name().equalsString("visitMethodInsn")) {
                if (subscriber) {
                    c.pop();
                    interfaceFlag(c);
                }
                c.with(e);
                subscriber = true;
            } else c.with(e);
        }
    }

    static final class ConfigManagerLookup implements CodeTransform {
        private boolean replacing;
        public void accept(CodeBuilder code, CodeElement element) {
            if (element instanceof ConstantInstruction constant
                    && ClassDesc.of("java.lang.invoke.MethodHandles$Lookup").equals(constant.constantValue())) {
                replacing = true;
            } else if (replacing && element instanceof Instruction) {
                if (element instanceof InvokeInstruction call && call.name().equalsString("in")) {
                    ClassDesc handles = ClassDesc.of("java.lang.invoke.MethodHandles");
                    code.ldc(ClassDesc.of("net.minecraftforge.common.config.ConfigManager"))
                            .invokestatic(handles, "lookup", MethodTypeDesc.ofDescriptor("()Ljava/lang/invoke/MethodHandles$Lookup;"))
                            .invokestatic(handles, "privateLookupIn", MethodTypeDesc.ofDescriptor(
                                    "(Ljava/lang/Class;Ljava/lang/invoke/MethodHandles$Lookup;)Ljava/lang/invoke/MethodHandles$Lookup;"));
                    replacing = false;
                }
            } else {
                code.with(element);
            }
        }
    }
}
