package emberbridge.patch.forge2864;

import java.lang.classfile.*;
import java.lang.classfile.instruction.FieldInstruction;
import java.lang.classfile.instruction.NewPrimitiveArrayInstruction;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;

import static java.lang.classfile.ClassFile.*;
import static java.lang.constant.ConstantDescs.CD_byte;

public record LazyLight(ClassLoader launchLoader) implements ClassFileTransformer {
    private static final ClassDesc NIBBLES = ClassDesc.of("net.minecraft.world.chunk.NibbleArray");
    private static final ClassDesc BYTES = CD_byte.arrayType();
    private static final String DATA = "field_76585_a";
    private static final String ALLOCATE = "emberbridge$allocateLight";
    private static final MethodTypeDesc ARRAY_RESULT = MethodTypeDesc.of(BYTES);

    @Override
    public byte[] transform(ClassLoader loader, String name, Class<?> current, ProtectionDomain domain, byte[] bytes) {
        if (!"net/minecraft/world/chunk/NibbleArray".equals(name)) return null;
        if (loader != launchLoader && (loader == null || loader.getClass().getClassLoader() != launchLoader)) return null;
        ClassFile cf = ClassFile.of();
        ClassModel model = cf.parse(bytes);
        // An access transformer can expose this field to other classes, which require a real array.
        if (model.fields().stream().noneMatch(f -> f.fieldName().equalsString(DATA)
                && f.fieldType().equalsString("[B") && (f.flags().flagsMask() & ACC_PRIVATE) != 0)) return null;
        byte[] result = cf.transformClass(model, LazyLight::transformElement);
        System.out.println("[EmberBridge] lazy light arrays enabled");
        return result;
    }

    private static void transformElement(ClassBuilder builder, ClassElement element) {
        if (element instanceof FieldModel field && field.fieldName().equalsString(DATA)) {
            builder.transformField(field, (f, e) -> {
                if (e instanceof AccessFlags flags) f.withFlags((flags.flagsMask() & ~ACC_FINAL) | ACC_VOLATILE);
                else f.with(e);
            });
            // Only the first allocation takes the monitor. Concurrent callers must receive the same array.
            builder.withMethodBody(ALLOCATE, ARRAY_RESULT, ACC_PRIVATE | ACC_SYNCHRONIZED | ACC_SYNTHETIC, c -> {
                c.aload(0).getfield(NIBBLES, DATA, BYTES).ifThen(Opcode.IFNULL, b ->
                        b.aload(0).sipush(2048).newarray(TypeKind.BYTE).putfield(NIBBLES, DATA, BYTES));
                c.aload(0).getfield(NIBBLES, DATA, BYTES).areturn();
            });
        } else if (element instanceof MethodModel method) {
            String name = method.methodName().stringValue();
            if (name.equals("<init>") && method.methodType().equalsString("()V")) {
                builder.transformMethod(method, MethodTransform.transformingCode(CodeTransform.ofStateful(Constructor::new)));
            } else if (name.equals("func_177480_a") || name.equals("func_177482_a") || name.equals("func_177481_a")) {
                builder.transformMethod(method, MethodTransform.transformingCode(new Access(name)));
            } else builder.with(element);
        } else builder.with(element);
    }

    // Only elide the byte array assigned to the light field. A coremod may allocate other arrays here.
    private static final class Constructor implements CodeTransform {
        private NewPrimitiveArrayInstruction allocation;

        public void accept(CodeBuilder c, CodeElement e) {
            if (allocation != null) {
                if (e instanceof FieldInstruction f && f.opcode() == Opcode.PUTFIELD
                        && f.owner().asSymbol().equals(NIBBLES) && f.name().equalsString(DATA)) {
                    c.pop().aconst_null();
                } else c.with(allocation);
                allocation = null;
            }
            if (e instanceof NewPrimitiveArrayInstruction a && a.typeKind() == TypeKind.BYTE) allocation = a;
            else c.with(e);
        }
    }

    private record Access(String method) implements CodeTransform {
        public void atStart(CodeBuilder c) {
            Label original = c.newLabel();
            c.aload(0).getfield(NIBBLES, DATA, BYTES).ifnonnull(original);
            if (!method.equals("func_177481_a")) {
                // For an invalid index, let the original array instruction throw its usual exception.
                Label allocate = c.newLabel();
                c.iload(1).bipush(12).iushr().ifne(allocate);
                if (method.equals("func_177480_a")) c.iconst_0().ireturn();
                else c.iload(2).bipush(15).iand().ifne(allocate).return_();
                c.labelBinding(allocate);
            }
            c.aload(0).invokespecial(NIBBLES, ALLOCATE, ARRAY_RESULT).pop();
            c.labelBinding(original);
        }

        public void accept(CodeBuilder c, CodeElement e) {
            c.with(e);
        }
    }
}
