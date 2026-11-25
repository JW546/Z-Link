package collaboration.runtime.aupa.schema;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import collaboration.runtime.aupa.descriptor.DeviceDescriptor;
import collaboration.runtime.aupa.descriptor.FieldDescriptor;

import java.util.LinkedHashMap;
import java.util.Map;

public final class SchemaParser {

    public Map<String, Object> parse(
            DeviceDescriptor descriptor,
            String payload) {

        if (descriptor == null || payload == null) {
            throw new IllegalArgumentException(
                "Descriptor and payload are required"
            );
        }

        JsonElement root = JsonParser.parseString(payload);

        if (!root.isJsonObject()) {
            throw new IllegalArgumentException(
                "Device payload must be a JSON object"
            );
        }

        JsonObject object = root.getAsJsonObject();

        Map<String, Object> values = new LinkedHashMap<>();

        for (Map.Entry<String, FieldDescriptor> entry
                : descriptor.fields.entrySet()) {

            String semantic = entry.getKey();
            FieldDescriptor field = entry.getValue();

            JsonElement value = object.get(field.sourceField);

            if (value == null || value.isJsonNull()) {
                if (field.required) {
                    throw new IllegalArgumentException(
                        "Missing required field: " + field.sourceField
                    );
                }
                continue;
            }

            values.put(
                semantic,
                convertValue(value, field.dataType, field.sourceField)
            );
        }

        return values;
    }

    private Object convertValue(
            JsonElement value,
            String dataType,
            String fieldName) {

        try {
            return switch (dataType.toLowerCase()) {
                case "string" -> {
                    if (!value.isJsonPrimitive()
                            || !value.getAsJsonPrimitive().isString()) {
                        throw new IllegalArgumentException(
                            "Expected string"
                        );
                    }
                    yield value.getAsString();
                }

                case "float32", "float64", "number" -> {
                    if (!value.isJsonPrimitive()
                            || !value.getAsJsonPrimitive().isNumber()) {
                        throw new IllegalArgumentException(
                            "Expected numeric value"
                        );
                    }

                    double number = value.getAsDouble();

                    if (!Double.isFinite(number)) {
                        throw new IllegalArgumentException(
                            "Non-finite number"
                        );
                    }

                    yield number;
                }

                case "int32", "int64", "integer" -> {
                    if (!value.isJsonPrimitive()
                            || !value.getAsJsonPrimitive().isNumber()) {
                        throw new IllegalArgumentException(
                            "Expected integer"
                        );
                    }

                    double number = value.getAsDouble();

                    if (!Double.isFinite(number)
                            || number != Math.rint(number)) {
                        throw new IllegalArgumentException(
                            "Expected integral number"
                        );
                    }

                    yield value.getAsLong();
                }

                case "boolean" -> {
                    if (!value.isJsonPrimitive()
                            || !value.getAsJsonPrimitive().isBoolean()) {
                        throw new IllegalArgumentException(
                            "Expected boolean"
                        );
                    }
                    yield value.getAsBoolean();
                }

                default -> throw new IllegalArgumentException(
                    "Unsupported data type: " + dataType
                );
            };

        } catch (RuntimeException e) {
            throw new IllegalArgumentException(
                "Invalid field " + fieldName + ": " + e.getMessage(),
                e
            );
        }
    }
}