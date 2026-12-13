package com.clintech.demo.Service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

@Service
public class PdfInspectionService {

    private static final int MIN_IMAGE_SIDE_PIXELS = 300;

    public record PageResult(int pageNumber, String text, boolean needsOcr) {
    }

    public List<PageResult> inspect(byte[] pdfBytes) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            int pageCount = document.getNumberOfPages();
            List<PageResult> results = new ArrayList<>(pageCount);

            for (int pageNumber = 1; pageNumber <= pageCount; pageNumber++) {
                stripper.setStartPage(pageNumber);
                stripper.setEndPage(pageNumber);

                String text = stripper.getText(document).strip();
                boolean hasSelectableText = text.codePoints().anyMatch(Character::isLetterOrDigit);

                boolean needsOcr = !hasSelectableText || hasLargeImage(document.getPage(pageNumber - 1).getResources(),
                        Collections.newSetFromMap(new IdentityHashMap<>()));

                results.add(new PageResult(pageNumber, text, needsOcr));
            }

            return results;
        }
    }

    private boolean hasLargeImage(PDResources resources, Set<COSDictionary> visited) throws IOException {

        if (resources == null || !visited.add(resources.getCOSObject())) {
            return false;
        }

        for (COSName name : resources.getXObjectNames()) {
            PDXObject object = resources.getXObject(name);

            if (object instanceof PDImageXObject image && image.getWidth() >= MIN_IMAGE_SIDE_PIXELS
                    && image.getHeight() >= MIN_IMAGE_SIDE_PIXELS) {
                return true;
            }

            if (object instanceof PDFormXObject form && hasLargeImage(form.getResources(), visited)) {
                return true;
            }
        }

        return false;
    }
}