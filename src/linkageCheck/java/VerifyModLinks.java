import java.util.*;
import java.util.jar.JarFile;
import org.objectweb.asm.*;

/** Check the actual SRG bytecode without booting Minecraft or loading optional mods. */
public final class VerifyModLinks {
    private static final String MOD = "com/sourceofmystery/";
    private record Member(String name, String descriptor) {}
    private record Ref(String caller, String owner, Member member, boolean isStatic) {}
    private record Definition(List<String> parents, Map<Member,Boolean> members) {}
    private final Map<String,Definition> classes = new HashMap<>();
    private final Set<Ref> refs = new LinkedHashSet<>();
    private final Set<String> required = new TreeSet<>();
    private final Set<String> errors = new TreeSet<>();

    private void require(Type type) {
        switch (type.getSort()) {
            case Type.ARRAY -> require(type.getElementType());
            case Type.OBJECT -> {
                if (type.getInternalName().startsWith(MOD)) required.add(type.getInternalName());
            }
            case Type.METHOD -> {
                require(type.getReturnType());
                for (Type argument : type.getArgumentTypes()) require(argument);
            }
        }
    }

    private void read(ClassReader reader) {
        String caller = reader.getClassName();
        List<String> parents = new ArrayList<>(Arrays.asList(reader.getInterfaces()));
        if (reader.getSuperName() != null) parents.add(reader.getSuperName());
        parents.forEach(parent -> require(Type.getObjectType(parent)));
        Map<Member,Boolean> members = new HashMap<>();
        if (classes.put(caller, new Definition(parents, members)) != null) errors.add("Duplicate class " + caller);
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            private void declare(int flags, String name, String desc) {
                require(Type.getType(desc));
                members.put(new Member(name, desc), (flags & Opcodes.ACC_STATIC) != 0);
            }
            @Override public FieldVisitor visitField(int flags, String name, String desc, String signature, Object value) {
                declare(flags, name, desc);
                return null;
            }
            @Override public MethodVisitor visitMethod(int flags, String name, String desc, String signature, String[] exceptions) {
                declare(flags, name, desc);
                return new MethodVisitor(Opcodes.ASM9) {
                    private void link(String owner, String method, String descriptor, boolean stat) {
                        require(Type.getType(descriptor));
                        if (owner.startsWith(MOD)) {
                            required.add(owner);
                            refs.add(new Ref(caller + "." + name, owner, new Member(method, descriptor), stat));
                        }
                    }
                    @Override public void visitMethodInsn(int op, String owner, String method, String descriptor, boolean itf) {
                        link(owner, method, descriptor, op == Opcodes.INVOKESTATIC);
                    }
                    @Override public void visitFieldInsn(int op, String owner, String field, String descriptor) {
                        link(owner, field, descriptor, op == Opcodes.GETSTATIC || op == Opcodes.PUTSTATIC);
                    }
                    @Override public void visitTypeInsn(int op, String type) { require(Type.getObjectType(type)); }
                    @Override public void visitLdcInsn(Object value) {
                        if (value instanceof Type type) require(type);
                        if (value instanceof Handle h) {
                            boolean stat = switch (h.getTag()) {
                                case Opcodes.H_INVOKESTATIC, Opcodes.H_GETSTATIC, Opcodes.H_PUTSTATIC -> true;
                                default -> false;
                            };
                            link(h.getOwner(), h.getName(), h.getDesc(), stat);
                        }
                    }
                    @Override public void visitInvokeDynamicInsn(String method, String desc, Handle boot, Object... args) {
                        require(Type.getType(desc));
                        visitLdcInsn(boot);
                        for (Object arg : args) visitLdcInsn(arg);
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
    }

    private void verify(Ref ref) {
        Deque<String> queue = new ArrayDeque<>();
        Set<String> visited = new HashSet<>();
        queue.add(ref.owner);
        boolean external = false;
        while (!queue.isEmpty()) {
            String owner = queue.remove();
            if (!visited.add(owner)) continue;
            Definition def = classes.get(owner);
            if (def == null) {
                // Minecraft and optional parents may supply inherited methods or fields.
                if (!owner.equals("java/lang/Object")) external = true;
                continue;
            }
            Boolean stat = def.members.get(ref.member);
            if (stat != null) {
                if (stat != ref.isStatic) errors.add("Static mismatch " + ref);
                return;
            }
            if (!ref.member.name.equals("<init>")) queue.addAll(def.parents);
        }
        if (!external) errors.add(ref.caller + " -> missing " + ref.owner + "." + ref.member.name + ref.member.descriptor);
    }

    public static void main(String[] args) throws Exception {
        VerifyModLinks check = new VerifyModLinks();
        try (JarFile jar = new JarFile(args[0])) {
            for (var entry : Collections.list(jar.entries())) {
                if (!entry.getName().startsWith(MOD) || !entry.getName().endsWith(".class")) continue;
                try (var stream = jar.getInputStream(entry)) {
                    check.read(new ClassReader(stream));
                }
            }
        }
        if (check.classes.isEmpty()) throw new IllegalStateException("No mod classes in " + args[0]);
        check.required.removeAll(check.classes.keySet());
        check.required.forEach(name -> check.errors.add("Missing class " + name));
        check.refs.forEach(check::verify);
        System.out.printf("Scanned %d mod classes, %d internal references%n", check.classes.size(), check.refs.size());
        if (!check.errors.isEmpty()) throw new IllegalStateException(String.join("\n", check.errors));
    }
}
