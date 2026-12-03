package emberbridge.patch.forge2864;

import java.lang.classfile.*;
import java.lang.classfile.instruction.ConstantInstruction;
import java.lang.classfile.instruction.InvokeInstruction;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/** Restore Java 8 UUID values only at provable literal call sites in legacy game code. */
final class LegacyUuidConstants {
    private static final String DESCRIPTOR = "(Ljava/lang/String;)Ljava/util/UUID;";
    private static final byte[] DESCRIPTOR_BYTES = DESCRIPTOR.getBytes(StandardCharsets.US_ASCII);
    private static final Pattern HEX_GROUPS = Pattern.compile("[0-9a-fA-F]+(?:-[0-9a-fA-F]+){4}-*");

    static boolean mightApply(byte[] bytes) {
        if (bytes.length < 8 || bytes[6] != 0 || Byte.toUnsignedInt(bytes[7]) > ClassFile.JAVA_8_VERSION) return false;
        // The method descriptor must occur literally in the constant pool. Avoid parsing unrelated classes.
        for (int i = 8; i <= bytes.length - DESCRIPTOR_BYTES.length; i++) {
            if (bytes[i] == '(' && Arrays.equals(bytes, i, i + DESCRIPTOR_BYTES.length,
                    DESCRIPTOR_BYTES, 0, DESCRIPTOR_BYTES.length)) return true;
        }
        return false;
    }

    static ClassTransform findPatch(ClassModel model) {
        Map<String, CodeTransform> methods = new HashMap<>();
        for (MethodModel method : model.methods()) {
            if (method.code().isEmpty()) continue;
            CodeTransform patch = findLiteralLoads(method.code().get());
            if (patch != null) methods.put(methodKey(method), patch);
        }
        if (methods.isEmpty()) return null;
        return (builder, element) -> {
            if (element instanceof MethodModel method) {
                CodeTransform patch = methods.get(methodKey(method));
                if (patch != null) {
                    builder.transformMethod(method, MethodTransform.transformingCode(patch));
                    return;
                }
            }
            builder.with(element);
        };
    }

    private static String methodKey(MethodModel method) {
        return method.methodName().stringValue() + method.methodType().stringValue();
    }

    private static CodeTransform findLiteralLoads(CodeModel code) {
        Map<Integer, String> replacements = new HashMap<>();
        Instruction previous = null;
        int index = 0;
        for (CodeElement element : code) {
            if (!(element instanceof Instruction instruction)) continue;
            if (instruction instanceof InvokeInstruction call && call.opcode() == Opcode.INVOKESTATIC
                    && call.owner().asInternalName().equals("java/util/UUID") && call.name().equalsString("fromString")
                    && call.type().equalsString(DESCRIPTOR) && previous instanceof ConstantInstruction literal
                    && literal.constantValue() instanceof String value) {
                String replacement = canonicalReplacement(value);
                if (replacement != null) replacements.put(index - 1, replacement);
            }
            previous = instruction;
            index++;
        }
        if (replacements.isEmpty()) return null;
        // Change only this load. Other uses of the same pool entry and other paths into the call stay intact.
        return CodeTransform.ofStateful(() -> new CodeTransform() {
            private int index;
            public void accept(CodeBuilder builder, CodeElement element) {
                String replacement = element instanceof Instruction ? replacements.get(index++) : null;
                if (replacement == null) builder.with(element);
                else builder.ldc(replacement);
            }
        });
    }

    private static String canonicalReplacement(String value) {
        if (!HEX_GROUPS.matcher(value).matches()) return null;
        // Java 8 split away trailing empty groups and combined signed-long hex parses without masking.
        String[] groups = value.split("-");
        UUID legacy;
        try {
            long high = Long.parseLong(groups[0], 16);
            high = (high << 16) | Long.parseLong(groups[1], 16);
            high = (high << 16) | Long.parseLong(groups[2], 16);
            long low = (Long.parseLong(groups[3], 16) << 48) | Long.parseLong(groups[4], 16);
            legacy = new UUID(high, low);
        } catch (NumberFormatException rejectedByJava8) {
            return null;
        }
        try {
            if (legacy.equals(UUID.fromString(value))) return null;
        } catch (IllegalArgumentException rejectedByCurrentJdk) {
            // Use the canonical spelling below.
        }
        return legacy.toString();
    }
}
