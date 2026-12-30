package com.example.backend.service;

import com.drew.imaging.jpeg.JpegMetadataReader;
import com.drew.lang.ByteArrayReader;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.drew.metadata.exif.ExifReader;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.*;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

@Service
public class ImageProcessingService {

    private static final int MAX_BYTES = 10 * 1024 * 1024;
    private static final long MAX_PIXELS = 32_000_000L;
    private static final int MAX_EDGE = 1600;
    private static final float JPEG_QUALITY = 0.90f;
    private static final int MAX_EXIF_BYTES = 1024 * 1024;

    // 가공된 이미지 반환
    public record ProcessedImage(
            byte[] bytes,
            String extension
    ) {
    }

    // 이미지 검증 및 가공
    public ProcessedImage process(MultipartFile file) {

        // 1. 파일 존재 여부 및 용량 검증
        if (file == null || file.isEmpty()) {
            throw invalid("사진을 선택해주세요.");
        }

        if (file.getSize() > MAX_BYTES) {
            throw tooLarge();
        }

        // 2. 파일 확장자 검증
        String name = file.getOriginalFilename();

        String suffix = name == null || !name.contains(".")
                ? ""
                : name.substring(name.lastIndexOf('.') + 1)
                .toLowerCase(Locale.ROOT);

        if (!List.of("jpg", "jpeg", "png").contains(suffix)) {
            throw invalid("JPG, JPEG, PNG 파일만 업로드할 수 있습니다.");
        }

        // 3. 실제 파일 데이터 읽기
        byte[] bytes;

        try (InputStream in = file.getInputStream()) {
            bytes = in.readNBytes(MAX_BYTES + 1);
        } catch (IOException e) {
            throw invalid("사진 파일을 읽을 수 없습니다.");
        }

        if (bytes.length > MAX_BYTES) {
            throw tooLarge();
        }

        // 4. 실제 이미지 형식 및 해상도 검증
        try (var input = new MemoryCacheImageInputStream(
                new ByteArrayInputStream(bytes))) {

            Iterator<ImageReader> readers =
                    ImageIO.getImageReaders(input);

            if (!readers.hasNext()) {
                throw invalid("지원하지 않는 이미지 파일입니다.");
            }

            ImageReader reader = readers.next();

            try {
                String format = reader.getFormatName()
                        .toLowerCase(Locale.ROOT);

                boolean png = format.equals("png");

                if (!(png && suffix.equals("png"))
                        && !(format.equals("jpeg")
                        && (suffix.equals("jpg")
                        || suffix.equals("jpeg")))) {

                    throw invalid(
                            "파일 확장자와 실제 이미지 형식이 일치하지 않습니다."
                    );
                }

                reader.setInput(input, true, true);

                int width = reader.getWidth(0);
                int height = reader.getHeight(0);

                if (width <= 0 || height <= 0
                        || (long) width * height > MAX_PIXELS) {

                    throw invalid(
                            "이미지의 전체 픽셀 수는 3200만 이하여야 합니다."
                    );
                }

                // 5. 이미지 방향 정보 확인
                int orientation = readOrientation(bytes, png);

                // 6. 대형 이미지 디코딩 시 메모리 사용량 감소
                int step = Math.max(
                        1, Math.max(width, height) / MAX_EDGE
                );

                ImageReadParam param = reader.getDefaultReadParam();
                param.setSourceSubsampling(step, step, 0, 0);

                BufferedImage source = reader.read(0, param);

                if (source == null) {
                    throw invalid("손상된 이미지입니다.");
                }

                // 7. 이미지 방향 보정 및 크기 조절
                BufferedImage result = resizeAndOrient(
                        source, width, height, orientation, png
                );

                source.flush();

                try {
                    // 8. 원본 메타데이터 없이 재인코딩
                    return new ProcessedImage(
                            encode(result, png),
                            png ? "png" : "jpg"
                    );
                } finally {
                    result.flush();
                }

            } finally {
                reader.dispose();
            }

        } catch (ResponseStatusException e) {
            throw e;

        } catch (Exception e) {
            throw invalid("손상되었거나 처리할 수 없는 이미지입니다.");
        }
    }

    // EXIF 방향 정보 확인
    private int readOrientation(byte[] bytes, boolean png)
            throws Exception {

        Metadata metadata;

        if (png) {

            metadata = new Metadata();

            // PNG 파일의 eXIf 청크만 확인
            int offset = 8;

            while (offset <= bytes.length - 12) {

                int length = ByteBuffer
                        .wrap(bytes, offset, 4)
                        .getInt();

                if (length < 0
                        || (long) offset + 12 + length > bytes.length) {

                    throw invalid("손상된 PNG 파일입니다.");
                }

                if (bytes[offset + 4] == 'e'
                        && bytes[offset + 5] == 'X'
                        && bytes[offset + 6] == 'I'
                        && bytes[offset + 7] == 'f') {

                    if (length > MAX_EXIF_BYTES) {
                        throw invalid("이미지 방향 정보가 너무 큽니다.");
                    }

                    byte[] exifBytes = Arrays.copyOfRange(
                            bytes,
                            offset + 8,
                            offset + 8 + length
                    );

                    new ExifReader().extract(
                            new ByteArrayReader(exifBytes),
                            metadata
                    );

                    break;
                }

                offset += 12 + length;
            }

        } else {

            metadata = JpegMetadataReader.readMetadata(
                    new ByteArrayInputStream(bytes),
                    List.of(new ExifReader())
            );
        }

        ExifIFD0Directory exif =
                metadata.getFirstDirectoryOfType(
                        ExifIFD0Directory.class
                );

        Integer value = exif == null
                ? null
                : exif.getInteger(ExifIFD0Directory.TAG_ORIENTATION);

        return value != null && value >= 1 && value <= 8
                ? value
                : 1;
    }

    // 이미지 회전, 반전 및 해상도 조정
    private BufferedImage resizeAndOrient(
            BufferedImage source,
            int originalWidth,
            int originalHeight,
            int orientation,
            boolean png
    ) {

        int w = source.getWidth();
        int h = source.getHeight();

        boolean swap = orientation >= 5;

        int orientedW = swap ? h : w;
        int orientedH = swap ? w : h;

        double ratio = Math.min(
                1.0,
                (double) MAX_EDGE
                        / Math.max(originalWidth, originalHeight)
        );

        int targetW = Math.max(
                1, (int) Math.round(
                        (swap ? originalHeight : originalWidth) * ratio
                )
        );

        int targetH = Math.max(
                1, (int) Math.round(
                        (swap ? originalWidth : originalHeight) * ratio
                )
        );

        BufferedImage result = new BufferedImage(
                targetW,
                targetH,
                png
                        ? BufferedImage.TYPE_INT_ARGB
                        : BufferedImage.TYPE_INT_RGB
        );

        // EXIF Orientation 1~8 방향 보정
        AffineTransform transform = switch (orientation) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, w, 0);
            case 3 -> new AffineTransform(-1, 0, 0, -1, w, h);
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, h);
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
            case 6 -> new AffineTransform(0, 1, -1, 0, h, 0);
            case 7 -> new AffineTransform(0, -1, -1, 0, h, w);
            case 8 -> new AffineTransform(0, -1, 1, 0, 0, w);
            default -> new AffineTransform();
        };

        Graphics2D graphics = result.createGraphics();

        try {
            graphics.setRenderingHint(
                    RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BICUBIC
            );

            graphics.scale(
                    (double) targetW / orientedW,
                    (double) targetH / orientedH
            );

            graphics.drawImage(source, transform, null);

        } finally {
            graphics.dispose();
        }

        return result;
    }

    // 이미지 재인코딩 및 JPEG 압축 품질 설정
    private byte[] encode(BufferedImage image, boolean png)
            throws IOException {

        ByteArrayOutputStream buffer =
                new ByteArrayOutputStream();

        ImageWriter writer = ImageIO
                .getImageWritersByFormatName(png ? "png" : "jpeg")
                .next();

        try (var output =
                     new MemoryCacheImageOutputStream(buffer)) {

            writer.setOutput(output);

            ImageWriteParam param =
                    writer.getDefaultWriteParam();

            if (!png) {
                param.setCompressionMode(
                        ImageWriteParam.MODE_EXPLICIT
                );

                param.setCompressionQuality(JPEG_QUALITY);
            }

            writer.write(
                    null,
                    new IIOImage(image, null, null),
                    param
            );

            output.flush();

        } finally {
            writer.dispose();
        }

        return buffer.toByteArray();
    }

    // 잘못된 이미지 요청 처리
    private ResponseStatusException invalid(String message) {

        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                message
        );
    }

    // 파일 용량 초과 처리
    private ResponseStatusException tooLarge() {

        return new ResponseStatusException(
                HttpStatus.valueOf(413),
                "사진은 10MB 이하여야 합니다."
        );
    }
}