package io.github.fonaziero.presettle.ingestion;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;

import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.ComposedSchema;
import io.swagger.v3.oas.models.media.ObjectSchema;

/** Keep Swagger UI's "Try it out" request bodies identical to the downloadable XML samples. */
@Component
class ScreeningRequestExamples implements OperationCustomizer {

    @Override
    public Operation customize(Operation operation, HandlerMethod handlerMethod) {
        if (handlerMethod.getBeanType() != ScreeningController.class || operation.getRequestBody() == null) {
            return operation;
        }

        var xml = operation.getRequestBody().getContent().get(MediaType.APPLICATION_XML_VALUE);
        if (xml == null || xml.getExamples() == null) {
            return operation;
        }

        // A single object schema makes Swagger UI require a fixed XML root. The envelope name varies.
        xml.setSchema(new ComposedSchema()
                .addOneOfItem(new ObjectSchema().title("Bare Document").addRequiredItem("FIToFICstmrCdtTrf"))
                .addOneOfItem(new ObjectSchema().title("Envelope").addRequiredItem("AppHdr").addRequiredItem("Document")));

        // Swagger UI resolves external XML examples as base64. Inline the same files as text instead.
        for (var example : xml.getExamples().values()) {
            String path = example.getExternalValue();
            if (path == null || !path.startsWith("/samples/")) {
                continue;
            }
            var sample = new ClassPathResource("static" + path);
            try {
                example.setValue(sample.getContentAsString(StandardCharsets.UTF_8));
                example.setExternalValue(null);
            } catch (IOException e) {
                throw new UncheckedIOException("Cannot read screening example " + path, e);
            }
        }
        return operation;
    }
}
