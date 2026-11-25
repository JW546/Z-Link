package collaboration.runtime.aupa.mapping;

import collaboration.runtime.aupa.descriptor.DeviceDescriptor;
import collaboration.runtime.aupa.descriptor.FieldDescriptor;
import collaboration.runtime.aupa.semantic.SemanticMatcher;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class MappingGenerator {

    private final SemanticMatcher matcher;

    public MappingGenerator() {
        this.matcher = new SemanticMatcher();
    }

    public MappingProfile generate(
            DeviceDescriptor descriptor) {

        Map<String, FieldDescriptor> matched =
            matcher.match(descriptor);

        Map<String, MappingRule> rules =
            new LinkedHashMap<>();

        for (Map.Entry<String, FieldDescriptor> entry
                : matched.entrySet()) {

            String semantic = entry.getKey();
            FieldDescriptor field = entry.getValue();

            MappingRule rule = new MappingRule(
                semantic,
                field.sourceField,
                field.dataType,
                field.unit,
                field.required
            );

            rules.put(semantic, rule);
        }

        return new MappingProfile(
            descriptor.descriptorId,
            descriptor.protocolName,
            descriptor.protocolVersion,
            rules
        );
    }

    public static final class MappingRule {

        public final String semantic;
        public final String sourceField;
        public final String dataType;
        public final String unit;
        public final boolean required;

        public MappingRule(
                String semantic,
                String sourceField,
                String dataType,
                String unit,
                boolean required) {

            this.semantic = semantic;
            this.sourceField = sourceField;
            this.dataType = dataType;
            this.unit = unit;
            this.required = required;
        }
    }

    public static final class MappingProfile {

        public final String descriptorId;
        public final String protocolName;
        public final String protocolVersion;

        private final Map<String, MappingRule> rules;

        public MappingProfile(
                String descriptorId,
                String protocolName,
                String protocolVersion,
                Map<String, MappingRule> rules) {

            this.descriptorId = descriptorId;
            this.protocolName = protocolName;
            this.protocolVersion = protocolVersion;

            this.rules = Collections.unmodifiableMap(
                new LinkedHashMap<>(rules)
            );
        }

        public Map<String, MappingRule> rules() {
            return rules;
        }

        public MappingRule rule(String semantic) {
            MappingRule rule = rules.get(semantic);

            if (rule == null) {
                throw new IllegalArgumentException(
                    "Mapping rule not found: " + semantic
                );
            }

            return rule;
        }
    }
}