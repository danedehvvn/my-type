package com.example.backend.service;

import com.drew.imaging.jpeg.JpegMetadataReader;
import com.drew.metadata.exif.ExifIFD0Directory;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.*;

class ImageProcessingServiceTest {

    private final ImageProcessingService processor =
            new ImageProcessingService();

    // 1. 해상도 축소 및 PNG 투명 배경 유지
    @Test
    void 이미지_해상도를_축소하고_투명배경을_유지한다()
            throws Exception {

        BufferedImage original = new BufferedImage(
                2000, 1000,
                BufferedImage.TYPE_INT_ARGB
        );

        original.setRGB(1000, 500, Color.RED.getRGB());

        var result = processor.process(
                file("photo.png", encode(original, "png"))
        );

        BufferedImage saved = ImageIO.read(
                new ByteArrayInputStream(result.bytes())
        );

        assertEquals("png", result.extension());
        assertEquals(1600, saved.getWidth());
        assertEquals(800, saved.getHeight());

        // 투명도 확인
        assertEquals(0, saved.getRGB(0, 0) >>> 24);
    }

    // 2. EXIF 방향 보정 및 메타데이터 제거
    @Test
    void JPEG_회전정보를_적용하고_EXIF를_제거한다()
            throws Exception {

        BufferedImage original = new BufferedImage(
                40, 20,
                BufferedImage.TYPE_INT_RGB
        );

        byte[] jpeg = encode(original, "jpeg");

        byte[] withExif = addOrientation(jpeg, 6);

        // 원본에 EXIF 방향 정보가 있는지 먼저 검증
        ExifIFD0Directory before =
                JpegMetadataReader.readMetadata(
                        new ByteArrayInputStream(withExif)
                ).getFirstDirectoryOfType(
                        ExifIFD0Directory.class
                );

        assertNotNull(before);

        assertEquals(
                6,
                before.getInt(ExifIFD0Directory.TAG_ORIENTATION)
        );

        var result = processor.process(
                file("photo.jpg", withExif)
        );

        BufferedImage saved = ImageIO.read(
                new ByteArrayInputStream(result.bytes())
        );

        // 회전 이후 가로·세로 변경 확인
        assertEquals(20, saved.getWidth());
        assertEquals(40, saved.getHeight());
        assertEquals("jpg", result.extension());

        // 처리 이후 EXIF 정보 제거 확인
        assertNull(
                JpegMetadataReader.readMetadata(
                        new ByteArrayInputStream(result.bytes())
                ).getFirstDirectoryOfType(
                        ExifIFD0Directory.class
                )
        );
    }

    // 3. 비어 있는 파일 검증
    @Test
    void 비어있는_파일을_거부한다() {

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> processor.process(
                        file("photo.jpg", new byte[0])
                )
        );

        assertEquals(400, exception.getStatusCode().value());
    }

    // 4. 허용하지 않는 확장자 검증
    @Test
    void 허용하지않는_확장자를_거부한다()
            throws Exception {

        byte[] png = encode(
                new BufferedImage(
                        10, 10, BufferedImage.TYPE_INT_ARGB
                ),
                "png"
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> processor.process(
                        file("photo.txt", png)
                )
        );

        assertEquals(400, exception.getStatusCode().value());
    }

    // 5. 확장자와 실제 이미지 형식 검증
    @Test
    void 확장자와_실제_이미지형식이_다르면_거부한다()
            throws Exception {

        byte[] png = encode(
                new BufferedImage(
                        10, 10, BufferedImage.TYPE_INT_ARGB
                ),
                "png"
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> processor.process(
                        file("photo.jpg", png)
                )
        );

        assertEquals(400, exception.getStatusCode().value());
    }

    // 6. 이미지로 위장한 파일 검증
    @Test
    void 이미지로_위장한_파일을_거부한다() {

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> processor.process(
                        file("fake.jpg", new byte[]{1, 2, 3})
                )
        );

        assertEquals(400, exception.getStatusCode().value());
    }

    // 7. 최대 업로드 용량 검증
    @Test
    void 이미지_용량이_10MB를_초과하면_거부한다() {

        byte[] oversized = new byte[
                10 * 1024 * 1024 + 1
                ];

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> processor.process(
                        file("large.png", oversized)
                )
        );

        assertEquals(413, exception.getStatusCode().value());
    }

    // 8. 최대 픽셀 수 검증
    @Test
    void 이미지가_3200만_픽셀을_초과하면_거부한다()
            throws Exception {

        BufferedImage original = new BufferedImage(
                6000, 5500,
                BufferedImage.TYPE_BYTE_BINARY
        );

        byte[] png = encode(original, "png");

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> processor.process(
                        file("large.png", png)
                )
        );

        assertEquals(400, exception.getStatusCode().value());
    }

    // 테스트용 업로드 파일 생성
    private MockMultipartFile file(
            String name,
            byte[] content
    ) {
        return new MockMultipartFile(
                "image",
                name,
                "application/octet-stream",
                content
        );
    }

    // 테스트용 이미지를 byte 배열로 변환
    private byte[] encode(
            BufferedImage image,
            String format
    ) throws Exception {

        ByteArrayOutputStream out =
                new ByteArrayOutputStream();

        assertTrue(ImageIO.write(image, format, out));

        return out.toByteArray();
    }

    // 테스트 JPEG에 EXIF 방향 정보 추가
    private byte[] addOrientation(
            byte[] jpeg,
            int orientation
    ) throws Exception {

        ByteBuffer tiff = ByteBuffer.allocate(26)
                .order(ByteOrder.LITTLE_ENDIAN);

        tiff.put((byte) 'I')
                .put((byte) 'I')
                .putShort((short) 42)
                .putInt(8);

        tiff.putShort((short) 1)
                .putShort((short) 0x0112)
                .putShort((short) 3)
                .putInt(1);

        tiff.putShort((short) orientation)
                .putShort((short) 0)
                .putInt(0);

        ByteArrayOutputStream out =
                new ByteArrayOutputStream();

        out.write(jpeg, 0, 2);

        out.write(new byte[]{
                (byte) 0xff, (byte) 0xe1,
                0, 34,
                'E', 'x', 'i', 'f', 0, 0
        });

        out.write(tiff.array());

        out.write(jpeg, 2, jpeg.length - 2);

        return out.toByteArray();
    }
}