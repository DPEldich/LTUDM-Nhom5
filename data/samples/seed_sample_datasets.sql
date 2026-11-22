-- ==============================================================================
-- AlgoVisual: Nạp toàn bộ dữ liệu mẫu (System Seed Datasets)
-- Nối trực tiếp 10 bộ Đồ thị có hướng và 10 bộ Lập lịch CPU từ data/samples/
-- vào bảng datasets với owner_id = NULL (Hệ thống) và visibility = 'PUBLIC'
-- ==============================================================================

-- Serialize seed runs and keep existing IDs, usage events and stars.
BEGIN;
SELECT pg_advisory_xact_lock(713455901);
-- Existing system samples are identified by type and title and are left intact.

-- 2. Nạp 10 bộ dữ liệu Đồ thị có hướng (GRAPH)
INSERT INTO datasets (id, owner_id, type, title, description, visibility, canonical_data, config_metadata, version, usage_count, created_at, updated_at)
SELECT '21acaca4-0b4d-5a69-fb75-70673ebc2bad'::uuid, NULL, 'GRAPH', 'Mạng dòng chảy phân tầng (graph-01)', 'Mạng dòng chảy phân tầng 20 đỉnh (Layered Flow Network) với đường đi có hướng đa dạng: 2 chiều khác trọng số, đối xứng và 1 chiều.', 'PUBLIC', '{"nodes":["A","B","C","D","E","F","G","H","I","J","K","L","M","N","O","P","Q","R","S","T"],"edges":[["A","B",4],["B","A",2],["C","F",5],["F","C",2],["F","I",4],["I","F",2],["I","L",5],["L","I",3],["L","P",5],["P","L",3],["P","S",4],["S","P",2],["M","Q",5],["Q","M",3],["Q","T",4],["T","Q",2],["D","G",4],["G","D",2],["G","K",4],["K","G",2],["K","N",5],["N","K",3],["N","R",4],["R","N",2],["R","T",6],["T","R",3],["B","E",3],["E","B",3],["E","F",3],["F","E",3],["F","G",3],["G","F",3],["F","J",3],["J","F",3],["J","M",3],["M","J",3],["I","M",3],["M","I",3],["M","N",3],["N","M",3],["L","M",3],["M","L",3],["M","P",4],["P","M",4],["P","Q",3],["Q","P",3],["Q","S",3],["S","Q",3],["Q","R",3],["R","Q",3],["S","T",3],["T","S",3],["A","C",3],["A","D",4],["B","F",4],["C","G",3],["D","H",4],["E","I",4],["G","J",4],["H","K",3],["J","N",4],["K","O",5],["O","R",4],["N","Q",4]],"mode":"Directed","source":"A","destination":"T","algorithm":"Dijkstra"}'::jsonb, '{"algorithm":"Dijkstra","mode":"Directed","source":"A","destination":"T"}'::jsonb, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM datasets WHERE owner_id IS NULL AND type = 'GRAPH' AND title = 'Mạng dòng chảy phân tầng (graph-01)')
ON CONFLICT (id) DO NOTHING;

INSERT INTO datasets (id, owner_id, type, title, description, visibility, canonical_data, config_metadata, version, usage_count, created_at, updated_at)
SELECT '98ad2bf7-63a7-3fef-cad3-808e3a3e4051'::uuid, NULL, 'GRAPH', 'Mô hình hai cụm vệ tinh (graph-02)', 'Mô hình 2 cụm trung tâm vệ tinh (Dual-Hub Clustered) kết nối qua 2 trạm trung chuyển C1, C2.', 'PUBLIC', '{"nodes":["C1","C2","S1","S2","S3","S4","S5","S6","S7","S8","S9","S10"],"edges":[["S1","C1",4],["C1","S1",2],["C1","C2",5],["C2","C1",3],["C2","S10",4],["S10","C2",2],["S4","C1",3],["C1","S4",2],["C2","S7",5],["S7","C2",3],["S5","S6",6],["S6","S5",4],["S2","C1",3],["C1","S2",3],["C2","S8",2],["S8","C2",2],["C2","S9",4],["S9","C2",4],["S1","S2",3],["S2","S1",3],["S6","S7",2],["S7","S6",2],["S9","S10",2],["S10","S9",2],["S3","C1",4],["S3","S4",3],["S4","S5",3],["S5","C1",5],["C2","S6",3],["S7","S8",3]],"mode":"Directed","source":"S1","destination":"S10","algorithm":"Dijkstra"}'::jsonb, '{"algorithm":"Dijkstra","mode":"Directed","source":"S1","destination":"S10"}'::jsonb, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM datasets WHERE owner_id IS NULL AND type = 'GRAPH' AND title = 'Mô hình hai cụm vệ tinh (graph-02)')
ON CONFLICT (id) DO NOTHING;

INSERT INTO datasets (id, owner_id, type, title, description, visibility, canonical_data, config_metadata, version, usage_count, created_at, updated_at)
SELECT '0877b72d-683d-333b-9ae9-06d2dbd3f440'::uuid, NULL, 'GRAPH', 'Mạng lưới ma trận ô cờ (graph-03)', 'Mạng lưới ô cờ 3x4 kèm đường chéo có hướng (Grid Lattice) kiểm thử đối sánh Dijkstra và A*.', 'PUBLIC', '{"nodes":["A1","A2","A3","A4","B1","B2","B3","B4","C1","C2","C3","C4"],"edges":[["A1","A2",4],["A2","A1",2],["B1","B2",3],["B2","B1",2],["B2","C3",4],["C3","B2",2],["C3","C4",4],["C4","C3",2],["A2","B2",5],["B2","A2",3],["A3","B3",3],["B3","A3",2],["B4","C4",3],["C4","B4",2],["A2","A3",2],["A3","A2",2],["B2","B3",3],["B3","B2",3],["B3","B4",2],["B4","B3",2],["C2","C3",2],["C3","C2",2],["A1","B1",3],["B1","A1",3],["B1","C1",2],["C1","B1",2],["B2","C2",3],["C2","B2",3],["B3","C3",3],["C3","B3",3],["A3","A4",4],["C1","C2",4],["A4","B4",3],["A2","B3",5],["B3","A4",4]],"mode":"Directed","source":"A1","destination":"C4","algorithm":"Dijkstra"}'::jsonb, '{"algorithm":"Dijkstra","mode":"Directed","source":"A1","destination":"C4"}'::jsonb, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM datasets WHERE owner_id IS NULL AND type = 'GRAPH' AND title = 'Mạng lưới ma trận ô cờ (graph-03)')
ON CONFLICT (id) DO NOTHING;

INSERT INTO datasets (id, owner_id, type, title, description, visibility, canonical_data, config_metadata, version, usage_count, created_at, updated_at)
SELECT '29dcec5b-2390-d6b9-066f-55eb2b714382'::uuid, NULL, 'GRAPH', 'Vòng xuyến hợp âm (graph-04)', 'Đồ thị vòng tròn 10 đỉnh có các dây cung xuyên tâm (Chordable Ring) tạo nhiều nhánh rẽ tối ưu.', 'PUBLIC', '{"nodes":["N0","N1","N2","N3","N4","N5","N6","N7","N8","N9"],"edges":[["N0","N1",3],["N1","N0",2],["N4","N5",4],["N5","N4",2],["N5","N6",3],["N6","N5",2],["N0","N8",5],["N8","N0",3],["N8","N5",5],["N5","N8",3],["N8","N9",4],["N9","N8",2],["N1","N2",3],["N2","N1",3],["N2","N3",2],["N3","N2",2],["N6","N7",3],["N7","N6",3],["N7","N0",3],["N0","N7",3],["N2","N9",3],["N9","N2",3],["N9","N4",3],["N4","N9",3],["N3","N4",4],["N1","N8",3],["N6","N8",4]],"mode":"Directed","source":"N0","destination":"N5","algorithm":"Dijkstra"}'::jsonb, '{"algorithm":"Dijkstra","mode":"Directed","source":"N0","destination":"N5"}'::jsonb, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM datasets WHERE owner_id IS NULL AND type = 'GRAPH' AND title = 'Vòng xuyến hợp âm (graph-04)')
ON CONFLICT (id) DO NOTHING;

INSERT INTO datasets (id, owner_id, type, title, description, visibility, canonical_data, config_metadata, version, usage_count, created_at, updated_at)
SELECT '7989be86-a9f6-0d4b-f5fd-709b6d372e23'::uuid, NULL, 'GRAPH', 'Cây phân cấp nhị phân (graph-05)', 'Cây phân cấp 15 đỉnh (Hierarchical Tree) mở rộng các đường liên kết ngang đa chiều.', 'PUBLIC', '{"nodes":["T01","T02","T03","T04","T05","T06","T07","T08","T09","T10","T11","T12","T13","T14","T15"],"edges":[["T01","T02",4],["T02","T01",2],["T01","T03",5],["T03","T01",3],["T02","T04",3],["T04","T02",2],["T03","T07",3],["T07","T03",2],["T06","T12",4],["T12","T06",2],["T07","T15",4],["T15","T07",2],["T06","T07",4],["T07","T06",2],["T11","T12",4],["T12","T11",2],["T02","T05",3],["T05","T02",3],["T03","T06",3],["T06","T03",3],["T04","T05",2],["T05","T04",2],["T05","T10",2],["T10","T05",2],["T05","T11",3],["T11","T05",3],["T06","T13",2],["T13","T06",2],["T07","T14",3],["T14","T07",3],["T09","T10",2],["T10","T09",2],["T13","T14",2],["T14","T13",2],["T04","T08",4],["T04","T09",3],["T08","T09",3],["T14","T15",2]],"mode":"Directed","source":"T01","destination":"T15","algorithm":"Dijkstra"}'::jsonb, '{"algorithm":"Dijkstra","mode":"Directed","source":"T01","destination":"T15"}'::jsonb, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM datasets WHERE owner_id IS NULL AND type = 'GRAPH' AND title = 'Cây phân cấp nhị phân (graph-05)')
ON CONFLICT (id) DO NOTHING;

INSERT INTO datasets (id, owner_id, type, title, description, visibility, canonical_data, config_metadata, version, usage_count, created_at, updated_at)
SELECT '1cad00d1-bc25-07b4-3a7d-fcece498c48d'::uuid, NULL, 'GRAPH', 'Đường trục cao tốc & gom (graph-06)', 'Mô hình mạng đường trục cao tốc liên tỉnh và đường gom địa phương 14 đỉnh.', 'PUBLIC', '{"nodes":["BB1","BB2","BB3","BB4","L01","L02","L03","L04","L05","L06","L07","L08","L09","L10"],"edges":[["BB1","BB2",3],["BB2","BB1",2],["BB2","BB3",3],["BB3","BB2",2],["BB3","BB4",3],["BB4","BB3",2],["L01","BB1",5],["BB1","L01",3],["BB4","L10",4],["L10","BB4",2],["L04","BB2",4],["BB2","L04",2],["L01","L02",3],["L02","L01",3],["L02","BB1",2],["BB1","L02",2],["L03","L04",2],["L04","L03",2],["L06","L07",2],["L07","L06",2],["L08","L09",3],["L09","L08",3],["L09","BB4",2],["BB4","L09",2],["L09","L10",2],["L10","L09",2],["L03","BB1",4],["L04","BB1",3],["L05","BB2",2],["BB3","L06",3],["L07","BB4",3],["BB3","L08",2],["L07","L10",4]],"mode":"Directed","source":"L01","destination":"L10","algorithm":"Dijkstra"}'::jsonb, '{"algorithm":"Dijkstra","mode":"Directed","source":"L01","destination":"L10"}'::jsonb, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM datasets WHERE owner_id IS NULL AND type = 'GRAPH' AND title = 'Đường trục cao tốc & gom (graph-06)')
ON CONFLICT (id) DO NOTHING;

INSERT INTO datasets (id, owner_id, type, title, description, visibility, canonical_data, config_metadata, version, usage_count, created_at, updated_at)
SELECT 'aee7fae8-856a-7cca-6221-59518de15b8d'::uuid, NULL, 'GRAPH', 'Bẫy đánh lừa Heuristic (graph-07)', 'Đồ thị bẫy đường vòng (Deceptive Heuristic Trap) chứng minh sự khác biệt giữa Dijkstra và A*.', 'PUBLIC', '{"nodes":["H01","H02","H03","H04","H05","H06","H07","H08","H09","H10","H11"],"edges":[["H01","H05",3],["H05","H01",2],["H05","H06",3],["H06","H05",1],["H09","H10",3],["H10","H09",2],["H10","H11",3],["H11","H10",1],["H02","H06",6],["H06","H02",4],["H04","H10",6],["H10","H04",4],["H06","H07",2],["H07","H06",2],["H07","H08",2],["H08","H07",2],["H08","H09",2],["H09","H08",2],["H03","H08",4],["H08","H03",4],["H01","H02",8],["H02","H03",9],["H03","H04",10],["H04","H11",8]],"mode":"Directed","source":"H01","destination":"H11","algorithm":"Dijkstra"}'::jsonb, '{"algorithm":"Dijkstra","mode":"Directed","source":"H01","destination":"H11"}'::jsonb, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM datasets WHERE owner_id IS NULL AND type = 'GRAPH' AND title = 'Bẫy đánh lừa Heuristic (graph-07)')
ON CONFLICT (id) DO NOTHING;

INSERT INTO datasets (id, owner_id, type, title, description, visibility, canonical_data, config_metadata, version, usage_count, created_at, updated_at)
SELECT '4ab45bcf-fa49-216e-16b6-7cbbe2ee2c22'::uuid, NULL, 'GRAPH', 'Cổ chai nối hai thung lũng (graph-08)', 'Mô hình hai thung lũng nối qua nút thắt cổ chai (Bridge Bottleneck) 12 đỉnh.', 'PUBLIC', '{"nodes":["W1","W2","W3","W4","W5","BR1","BR2","E1","E2","E3","E4","E5"],"edges":[["W1","W2",3],["W2","W1",2],["W4","BR1",4],["BR1","W4",2],["W5","BR2",4],["BR2","W5",2],["BR1","BR2",3],["BR2","BR1",2],["BR1","E1",4],["E1","BR1",2],["BR2","E2",4],["E2","BR2",2],["E4","E5",3],["E5","E4",2],["W1","W3",3],["W3","W1",3],["W2","W4",3],["W4","W2",3],["W3","W4",2],["W4","W3",2],["W4","W5",2],["W5","W4",2],["E1","E2",3],["E2","E1",3],["E1","E3",2],["E3","E1",2],["E2","E4",2],["E4","E2",2],["E3","E4",2],["E4","E3",2],["E3","E5",3],["E5","E3",3],["W2","W5",4],["W3","W5",2]],"mode":"Directed","source":"W1","destination":"E5","algorithm":"Dijkstra"}'::jsonb, '{"algorithm":"Dijkstra","mode":"Directed","source":"W1","destination":"E5"}'::jsonb, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM datasets WHERE owner_id IS NULL AND type = 'GRAPH' AND title = 'Cổ chai nối hai thung lũng (graph-08)')
ON CONFLICT (id) DO NOTHING;

INSERT INTO datasets (id, owner_id, type, title, description, visibility, canonical_data, config_metadata, version, usage_count, created_at, updated_at)
SELECT '333e35f1-9ad8-3953-e639-e143aac6c7d0'::uuid, NULL, 'GRAPH', 'Mạng lưới liên kết dày (graph-09)', 'Mạng lưới liên kết dày đặc (Dense Mesh Graph) 10 đỉnh với nhiều chu trình và đường thay thế.', 'PUBLIC', '{"nodes":["M01","M02","M03","M04","M05","M06","M07","M08","M09","M10"],"edges":[["M01","M02",4],["M02","M01",2],["M01","M04",3],["M04","M01",2],["M04","M06",3],["M06","M04",2],["M06","M10",6],["M10","M06",3],["M07","M10",5],["M10","M07",3],["M09","M10",3],["M10","M09",2],["M01","M03",4],["M03","M01",4],["M02","M03",3],["M03","M02",3],["M02","M06",4],["M06","M02",4],["M03","M05",2],["M05","M03",2],["M04","M05",3],["M05","M04",3],["M05","M07",2],["M07","M05",2],["M06","M07",3],["M07","M06",3],["M06","M08",2],["M08","M06",2],["M08","M10",3],["M10","M08",3],["M02","M04",3],["M03","M07",4],["M04","M07",5],["M05","M09",4],["M07","M09",3],["M08","M09",4]],"mode":"Directed","source":"M01","destination":"M10","algorithm":"Dijkstra"}'::jsonb, '{"algorithm":"Dijkstra","mode":"Directed","source":"M01","destination":"M10"}'::jsonb, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM datasets WHERE owner_id IS NULL AND type = 'GRAPH' AND title = 'Mạng lưới liên kết dày (graph-09)')
ON CONFLICT (id) DO NOTHING;

INSERT INTO datasets (id, owner_id, type, title, description, visibility, canonical_data, config_metadata, version, usage_count, created_at, updated_at)
SELECT 'ad341d0e-e658-d6bd-a6b5-898e8d385217'::uuid, NULL, 'GRAPH', 'Giao thông đô thị 16 giao lộ (graph-10)', 'Mạng lưới giao thông bàn cờ đô thị 16 giao lộ (City Transport Grid) gồm các tuyến 1 chiều và 2 chiều.', 'PUBLIC', '{"nodes":["X01","X02","X03","X04","X05","X06","X07","X08","X09","X10","X11","X12","X13","X14","X15","X16"],"edges":[["X01","X02",4],["X02","X01",2],["X02","X03",3],["X03","X02",2],["X05","X06",3],["X06","X05",2],["X06","X07",4],["X07","X06",2],["X10","X11",3],["X11","X10",2],["X11","X12",4],["X12","X11",2],["X15","X16",3],["X16","X15",2],["X01","X06",6],["X06","X01",4],["X06","X11",5],["X11","X06",3],["X11","X16",5],["X16","X11",3],["X03","X04",3],["X04","X03",3],["X07","X08",2],["X08","X07",2],["X09","X10",3],["X10","X09",3],["X13","X14",2],["X14","X13",2],["X14","X15",3],["X15","X14",3],["X01","X05",3],["X05","X01",3],["X05","X09",2],["X09","X05",2],["X02","X06",3],["X06","X02",3],["X06","X10",3],["X10","X06",3],["X03","X07",2],["X07","X03",2],["X07","X11",3],["X11","X07",3],["X04","X08",3],["X08","X04",3],["X08","X12",2],["X12","X08",2],["X12","X16",3],["X16","X12",3],["X09","X13",4],["X10","X14",2],["X11","X15",3],["X02","X07",4],["X07","X12",5],["X05","X10",4],["X10","X15",4]],"mode":"Directed","source":"X01","destination":"X16","algorithm":"Dijkstra"}'::jsonb, '{"algorithm":"Dijkstra","mode":"Directed","source":"X01","destination":"X16"}'::jsonb, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM datasets WHERE owner_id IS NULL AND type = 'GRAPH' AND title = 'Giao thông đô thị 16 giao lộ (graph-10)')
ON CONFLICT (id) DO NOTHING;

-- 3. Nạp 10 bộ dữ liệu Lập lịch CPU (CPU)
INSERT INTO datasets (id, owner_id, type, title, description, visibility, canonical_data, config_metadata, version, usage_count, created_at, updated_at)
SELECT 'c8bf3683-953c-c524-8a45-83ef1d6d81d6'::uuid, NULL, 'CPU', 'Chuẩn đối sánh cơ bản (cpu-01)', 'Tập 5 tiến trình cơ bản theo sách giáo khoa để đối chiếu chuẩn 6 thuật toán lập lịch.', 'PUBLIC', '[{"name":"P1","arrival":0,"burst":6,"priority":3},{"name":"P2","arrival":1,"burst":4,"priority":1},{"name":"P3","arrival":2,"burst":8,"priority":4},{"name":"P4","arrival":3,"burst":3,"priority":2},{"name":"P5","arrival":4,"burst":5,"priority":2}]'::jsonb, '{"algorithm":"FCFS"}'::jsonb, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM datasets WHERE owner_id IS NULL AND type = 'CPU' AND title = 'Chuẩn đối sánh cơ bản (cpu-01)')
ON CONFLICT (id) DO NOTHING;

INSERT INTO datasets (id, owner_id, type, title, description, visibility, canonical_data, config_metadata, version, usage_count, created_at, updated_at)
SELECT 'a6bdfffc-63ed-f1c0-593f-ac7b0daeaa42'::uuid, NULL, 'CPU', 'Đồng loạt đến tại t=0 (cpu-02)', '5 tiến trình cùng đến tại thời điểm 0 nhằm khử biến số thời điểm đến, làm nổi bật SJF và FCFS.', 'PUBLIC', '[{"name":"P1","arrival":0,"burst":10,"priority":4},{"name":"P2","arrival":0,"burst":1,"priority":1},{"name":"P3","arrival":0,"burst":2,"priority":3},{"name":"P4","arrival":0,"burst":7,"priority":5},{"name":"P5","arrival":0,"burst":5,"priority":2}]'::jsonb, '{"algorithm":"SJF"}'::jsonb, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM datasets WHERE owner_id IS NULL AND type = 'CPU' AND title = 'Đồng loạt đến tại t=0 (cpu-02)')
ON CONFLICT (id) DO NOTHING;

INSERT INTO datasets (id, owner_id, type, title, description, visibility, canonical_data, config_metadata, version, usage_count, created_at, updated_at)
SELECT '9058b32b-c95b-19d2-cf91-17c246cb66fb'::uuid, NULL, 'CPU', 'Khoảng lặng CPU rảnh rỗi (cpu-03)', '4 tiến trình tạo các khoảng trống IDLE trên trục thời gian để kiểm thử xử lý CPU rảnh.', 'PUBLIC', '[{"name":"P1","arrival":0,"burst":3,"priority":2},{"name":"P2","arrival":6,"burst":4,"priority":1},{"name":"P3","arrival":13,"burst":2,"priority":3},{"name":"P4","arrival":18,"burst":5,"priority":2}]'::jsonb, '{"algorithm":"FCFS"}'::jsonb, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM datasets WHERE owner_id IS NULL AND type = 'CPU' AND title = 'Khoảng lặng CPU rảnh rỗi (cpu-03)')
ON CONFLICT (id) DO NOTHING;

INSERT INTO datasets (id, owner_id, type, title, description, visibility, canonical_data, config_metadata, version, usage_count, created_at, updated_at)
SELECT '1f89ee41-4d38-d9e4-f109-35e1167932d3'::uuid, NULL, 'CPU', 'Hiệu ứng đoàn tàu Convoy (cpu-04)', 'Tiến trình P1 có burst lớn (25) đến đầu tiên, minh họa trực quan hiện tượng Convoy Effect.', 'PUBLIC', '[{"name":"P1","arrival":0,"burst":25,"priority":5},{"name":"P2","arrival":1,"burst":2,"priority":2},{"name":"P3","arrival":2,"burst":1,"priority":1},{"name":"P4","arrival":3,"burst":3,"priority":3},{"name":"P5","arrival":4,"burst":2,"priority":1}]'::jsonb, '{"algorithm":"FCFS"}'::jsonb, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM datasets WHERE owner_id IS NULL AND type = 'CPU' AND title = 'Hiệu ứng đoàn tàu Convoy (cpu-04)')
ON CONFLICT (id) DO NOTHING;

INSERT INTO datasets (id, owner_id, type, title, description, visibility, canonical_data, config_metadata, version, usage_count, created_at, updated_at)
SELECT '8414490d-0bc5-b387-9368-673bc2992598'::uuid, NULL, 'CPU', 'Chiếm quyền ưu tiên (cpu-05)', '6 tiến trình có độ ưu tiên biến thiên, kiểm thử cơ chế Preemptive vs Non-preemptive Priority.', 'PUBLIC', '[{"name":"P1","arrival":0,"burst":12,"priority":6},{"name":"P2","arrival":2,"burst":4,"priority":3},{"name":"P3","arrival":4,"burst":2,"priority":1},{"name":"P4","arrival":6,"burst":3,"priority":2},{"name":"P5","arrival":9,"burst":5,"priority":4},{"name":"P6","arrival":12,"burst":1,"priority":1}]'::jsonb, '{"algorithm":"Priority","priorityMode":"LOWER_FIRST"}'::jsonb, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM datasets WHERE owner_id IS NULL AND type = 'CPU' AND title = 'Chiếm quyền ưu tiên (cpu-05)')
ON CONFLICT (id) DO NOTHING;

INSERT INTO datasets (id, owner_id, type, title, description, visibility, canonical_data, config_metadata, version, usage_count, created_at, updated_at)
SELECT '2472d490-22d6-e4b5-22e4-cef5999e9281'::uuid, NULL, 'CPU', 'Độ nhạy Quantum Round Robin (cpu-06)', '5 tiến trình kiểm thử độ nhạy của lượng tử thời gian Round Robin (q=2, 4, 8) và số lần đổi ngữ cảnh.', 'PUBLIC', '[{"name":"P1","arrival":0,"burst":6,"priority":2},{"name":"P2","arrival":1,"burst":9,"priority":3},{"name":"P3","arrival":2,"burst":12,"priority":1},{"name":"P4","arrival":3,"burst":3,"priority":4},{"name":"P5","arrival":4,"burst":15,"priority":2}]'::jsonb, '{"algorithm":"RR","quantum":2}'::jsonb, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM datasets WHERE owner_id IS NULL AND type = 'CPU' AND title = 'Độ nhạy Quantum Round Robin (cpu-06)')
ON CONFLICT (id) DO NOTHING;

INSERT INTO datasets (id, owner_id, type, title, description, visibility, canonical_data, config_metadata, version, usage_count, created_at, updated_at)
SELECT 'a08afeb6-fc77-b6a6-ebc8-2099255e6593'::uuid, NULL, 'CPU', 'Cắt ngắn liên hoàn SRTF (cpu-07)', '5 tiến trình với thời gian còn lại ngắn liên tục xuất hiện để kích hoạt chiếm quyền trong SRTF.', 'PUBLIC', '[{"name":"P1","arrival":0,"burst":14,"priority":3},{"name":"P2","arrival":2,"burst":3,"priority":2},{"name":"P3","arrival":3,"burst":1,"priority":1},{"name":"P4","arrival":7,"burst":4,"priority":2},{"name":"P5","arrival":8,"burst":2,"priority":1}]'::jsonb, '{"algorithm":"SRTF"}'::jsonb, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM datasets WHERE owner_id IS NULL AND type = 'CPU' AND title = 'Cắt ngắn liên hoàn SRTF (cpu-07)')
ON CONFLICT (id) DO NOTHING;

INSERT INTO datasets (id, owner_id, type, title, description, visibility, canonical_data, config_metadata, version, usage_count, created_at, updated_at)
SELECT 'f5971806-41a7-7aa4-dc99-3a6a8b31f06f'::uuid, NULL, 'CPU', 'Bỏ đói tiến trình Starvation (cpu-08)', '7 tiến trình kiểm thử hiện tượng đói tài nguyên dài hạn của tiến trình ưu tiên thấp khi tiến trình ưu tiên cao liên tục đến.', 'PUBLIC', '[{"name":"P_Long","arrival":0,"burst":20,"priority":5},{"name":"P_Fast1","arrival":2,"burst":2,"priority":1},{"name":"P_Fast2","arrival":4,"burst":3,"priority":1},{"name":"P_Fast3","arrival":7,"burst":2,"priority":2},{"name":"P_Fast4","arrival":10,"burst":2,"priority":1},{"name":"P_Fast5","arrival":12,"burst":3,"priority":2},{"name":"P_Fast6","arrival":15,"burst":1,"priority":1}]'::jsonb, '{"algorithm":"Priority","priorityMode":"LOWER_FIRST"}'::jsonb, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM datasets WHERE owner_id IS NULL AND type = 'CPU' AND title = 'Bỏ đói tiến trình Starvation (cpu-08)')
ON CONFLICT (id) DO NOTHING;

INSERT INTO datasets (id, owner_id, type, title, description, visibility, canonical_data, config_metadata, version, usage_count, created_at, updated_at)
SELECT '97156f70-6546-4558-76ce-359859ffd27e'::uuid, NULL, 'CPU', 'Tải hỗn hợp đa nhiệm 10 tiến trình (cpu-09)', '10 tiến trình kích cỡ đa dạng mô phỏng tải đa nhiệm hệ điều hành thực tế.', 'PUBLIC', '[{"name":"Task01","arrival":0,"burst":5,"priority":3},{"name":"Task02","arrival":1,"burst":8,"priority":2},{"name":"Task03","arrival":3,"burst":2,"priority":1},{"name":"Task04","arrival":5,"burst":14,"priority":4},{"name":"Task05","arrival":7,"burst":4,"priority":2},{"name":"Task06","arrival":9,"burst":6,"priority":5},{"name":"Task07","arrival":12,"burst":1,"priority":1},{"name":"Task08","arrival":14,"burst":7,"priority":3},{"name":"Task09","arrival":16,"burst":3,"priority":2},{"name":"Task10","arrival":18,"burst":10,"priority":4}]'::jsonb, '{"algorithm":"RR","quantum":4}'::jsonb, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM datasets WHERE owner_id IS NULL AND type = 'CPU' AND title = 'Tải hỗn hợp đa nhiệm 10 tiến trình (cpu-09)')
ON CONFLICT (id) DO NOTHING;

INSERT INTO datasets (id, owner_id, type, title, description, visibility, canonical_data, config_metadata, version, usage_count, created_at, updated_at)
SELECT '30f896c7-50d6-e34c-b4a6-708e4d4673ae'::uuid, NULL, 'CPU', 'Hàng đợi phản hồi đa cấp MLFQ (cpu-10)', '6 tiến trình chạy trên 3 mức hàng đợi MLFQ (Q0: q=2, Q1: q=4, Q2: FCFS) và chu kỳ Priority Boost.', 'PUBLIC', '[{"name":"CPU_Bound","arrival":0,"burst":28,"priority":3},{"name":"Interactive_1","arrival":2,"burst":3,"priority":1},{"name":"Interactive_2","arrival":6,"burst":2,"priority":1},{"name":"Mixed_Job","arrival":9,"burst":8,"priority":2},{"name":"Interactive_3","arrival":15,"burst":4,"priority":1},{"name":"Batch_Job","arrival":18,"burst":16,"priority":4}]'::jsonb, '{"algorithm":"MLFQ","mlfqQ0":2,"mlfqQ1":4,"mlfqQ2":8,"mlfqBoost":20}'::jsonb, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM datasets WHERE owner_id IS NULL AND type = 'CPU' AND title = 'Hàng đợi phản hồi đa cấp MLFQ (cpu-10)')
ON CONFLICT (id) DO NOTHING;

-- 4. Cấp quyền truy cập cho role ứng dụng algovisual_app (nếu tồn tại)
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'algovisual_app') THEN
        GRANT SELECT, INSERT, UPDATE, DELETE ON datasets TO algovisual_app;
    END IF;
END $$;
COMMIT;
