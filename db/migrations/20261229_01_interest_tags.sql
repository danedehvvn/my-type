SET NAMES utf8mb4;

INSERT IGNORE INTO tags (tag_type, name) VALUES
('INTEREST', '맛집'), ('INTEREST', '카페'), ('INTEREST', '디저트'), ('INTEREST', '와인'),
('INTEREST', '맥주'), ('INTEREST', '요리'), ('INTEREST', '영화'), ('INTEREST', '전시'),
('INTEREST', '공연'), ('INTEREST', '음악'), ('INTEREST', '독서'), ('INTEREST', '사진'),
('INTEREST', '운동'), ('INTEREST', '등산'), ('INTEREST', '러닝'), ('INTEREST', '자전거'),
('INTEREST', '볼링'), ('INTEREST', '여행'), ('INTEREST', '캠핑'), ('INTEREST', '드라이브'),
('INTEREST', '산책'), ('INTEREST', '게임'), ('INTEREST', '보드게임'), ('INTEREST', '반려동물');
COMMIT;