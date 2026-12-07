/*
 Navicat Premium Dump SQL

 Source Server         : 线上-检修记录
 Source Server Type    : PostgreSQL
 Source Server Version : 170002 (170002)
 Source Host           : 10.8.54.24:5432
 Source Catalog        : game
 Source Schema         : public

 Target Server Type    : PostgreSQL
 Target Server Version : 170002 (170002)
 File Encoding         : 65001

 Date: 07/12/2026 11:38:24
*/


-- ----------------------------
-- Type structure for block_pos
-- ----------------------------
DROP TYPE IF EXISTS "public"."block_pos";
CREATE TYPE "public"."block_pos" AS (
  "id" int4,
  "r" int2,
  "c" int2,
  "rot" bool
);

-- ----------------------------
-- Table structure for g_modrianblocks_block
-- ----------------------------
DROP TABLE IF EXISTS "public"."g_modrianblocks_block";
CREATE TABLE "public"."g_modrianblocks_block" (
  "id" int2 NOT NULL DEFAULT 8,
  "w" int2 NOT NULL,
  "h" int2 NOT NULL,
  "color" varchar(7) COLLATE "pg_catalog"."default" NOT NULL,
  "is_fixed" bool NOT NULL,
  "board_id" int2 NOT NULL
)
;
COMMENT ON COLUMN "public"."g_modrianblocks_block"."id" IS '11个块的id';
COMMENT ON COLUMN "public"."g_modrianblocks_block"."w" IS '块宽度';
COMMENT ON COLUMN "public"."g_modrianblocks_block"."h" IS '块高度';
COMMENT ON COLUMN "public"."g_modrianblocks_block"."color" IS '块颜色';
COMMENT ON COLUMN "public"."g_modrianblocks_block"."is_fixed" IS '块是否固定到棋盘上';
COMMENT ON COLUMN "public"."g_modrianblocks_block"."board_id" IS '块所属的棋盘id';
COMMENT ON TABLE "public"."g_modrianblocks_block" IS '棋盘中可以摆放的block块';

-- ----------------------------
-- Records of g_modrianblocks_block
-- ----------------------------
INSERT INTO "public"."g_modrianblocks_block" VALUES (1, 1, 1, '#111111', 't', 1);
INSERT INTO "public"."g_modrianblocks_block" VALUES (2, 1, 2, '#111111', 't', 1);
INSERT INTO "public"."g_modrianblocks_block" VALUES (3, 1, 3, '#111111', 't', 1);
INSERT INTO "public"."g_modrianblocks_block" VALUES (4, 1, 4, '#e67e22', 'f', 1);
INSERT INTO "public"."g_modrianblocks_block" VALUES (5, 1, 5, '#10b981', 'f', 1);
INSERT INTO "public"."g_modrianblocks_block" VALUES (6, 2, 2, '#f472b6', 'f', 1);
INSERT INTO "public"."g_modrianblocks_block" VALUES (7, 2, 3, '#ef4444', 'f', 1);
INSERT INTO "public"."g_modrianblocks_block" VALUES (9, 2, 5, '#facc15', 'f', 1);
INSERT INTO "public"."g_modrianblocks_block" VALUES (10, 3, 3, '#22c55e', 'f', 1);
INSERT INTO "public"."g_modrianblocks_block" VALUES (11, 3, 4, '#3b82f6', 'f', 1);
INSERT INTO "public"."g_modrianblocks_block" VALUES (8, 2, 4, '#8b5cf6', 'f', 1);

-- ----------------------------
-- Table structure for g_modrianblocks_board
-- ----------------------------
DROP TABLE IF EXISTS "public"."g_modrianblocks_board";
CREATE TABLE "public"."g_modrianblocks_board" (
  "w" int2 NOT NULL DEFAULT 8,
  "h" int2 NOT NULL DEFAULT 8,
  "id" int2 NOT NULL
)
;
COMMENT ON COLUMN "public"."g_modrianblocks_board"."w" IS '棋盘宽度';
COMMENT ON COLUMN "public"."g_modrianblocks_board"."h" IS '棋盘高度';
COMMENT ON TABLE "public"."g_modrianblocks_board" IS '棋盘';

-- ----------------------------
-- Records of g_modrianblocks_board
-- ----------------------------
INSERT INTO "public"."g_modrianblocks_board" VALUES (8, 8, 1);

-- ----------------------------
-- Table structure for g_modrianblocks_levels
-- ----------------------------
DROP TABLE IF EXISTS "public"."g_modrianblocks_levels";
CREATE TABLE "public"."g_modrianblocks_levels" (
  "id" int4 NOT NULL,
  "board_id" int2 NOT NULL,
  "difficulty" int2 NOT NULL,
  "fixed" "public"."block_pos"[] NOT NULL,
  "dynamic" "public"."block_pos"[] NOT NULL
)
;
COMMENT ON COLUMN "public"."g_modrianblocks_levels"."board_id" IS '棋盘id';
COMMENT ON COLUMN "public"."g_modrianblocks_levels"."difficulty" IS '1简单 2普通 3困难';
COMMENT ON COLUMN "public"."g_modrianblocks_levels"."fixed" IS '固定块摆放';
COMMENT ON COLUMN "public"."g_modrianblocks_levels"."dynamic" IS '动态块摆放';
COMMENT ON TABLE "public"."g_modrianblocks_levels" IS '预生成的关卡';

-- ----------------------------
-- Records of g_modrianblocks_levels
-- ----------------------------

-- ----------------------------
-- Table structure for g_modrianblocks_user
-- ----------------------------
DROP TABLE IF EXISTS "public"."g_modrianblocks_user";
CREATE TABLE "public"."g_modrianblocks_user" (
  "user_id" varchar(50) COLLATE "pg_catalog"."default" NOT NULL,
  "user_name" varchar(20) COLLATE "pg_catalog"."default" NOT NULL,
  "user_pwd" varchar(40) COLLATE "pg_catalog"."default" NOT NULL,
  "user_pwd_update_at" timestamp(6),
  "user_create_at" timestamp(6) NOT NULL DEFAULT now()
)
;
COMMENT ON TABLE "public"."g_modrianblocks_user" IS '用户信息';

-- ----------------------------
-- Records of g_modrianblocks_user
-- ----------------------------

-- ----------------------------
-- Table structure for g_modrianblocks_user_level_record
-- ----------------------------
DROP TABLE IF EXISTS "public"."g_modrianblocks_user_level_record";
CREATE TABLE "public"."g_modrianblocks_user_level_record" (
  "user_id" varchar(50) COLLATE "pg_catalog"."default" NOT NULL,
  "level_id" int4 NOT NULL,
  "first_cleared_at" timestamp(6) NOT NULL,
  "last_cleared_at" timestamp(6) NOT NULL DEFAULT now(),
  "is_cleared" bool NOT NULL,
  "update_at" timestamp(6) NOT NULL
)
;
COMMENT ON COLUMN "public"."g_modrianblocks_user_level_record"."first_cleared_at" IS '首次通关时间';
COMMENT ON COLUMN "public"."g_modrianblocks_user_level_record"."last_cleared_at" IS '上次通关时间';
COMMENT ON COLUMN "public"."g_modrianblocks_user_level_record"."is_cleared" IS '上次是否通关(重玩的情况)';
COMMENT ON TABLE "public"."g_modrianblocks_user_level_record" IS '用户的通关详情';

-- ----------------------------
-- Records of g_modrianblocks_user_level_record
-- ----------------------------

-- ----------------------------
-- Table structure for g_modrianblocks_user_profile
-- ----------------------------
DROP TABLE IF EXISTS "public"."g_modrianblocks_user_profile";
CREATE TABLE "public"."g_modrianblocks_user_profile" (
  "user_id" varchar(50) COLLATE "pg_catalog"."default" NOT NULL,
  "last_attempt_level_id" int4 NOT NULL DEFAULT 1,
  "last_update_at" timestamp(6) NOT NULL DEFAULT now()
)
;
COMMENT ON TABLE "public"."g_modrianblocks_user_profile" IS '用户通关数据记录';

-- ----------------------------
-- Records of g_modrianblocks_user_profile
-- ----------------------------

-- ----------------------------
-- Primary Key structure for table g_modrianblocks_block
-- ----------------------------
ALTER TABLE "public"."g_modrianblocks_block" ADD CONSTRAINT "g_modrianblocks_block_pkey" PRIMARY KEY ("id");

-- ----------------------------
-- Primary Key structure for table g_modrianblocks_board
-- ----------------------------
ALTER TABLE "public"."g_modrianblocks_board" ADD CONSTRAINT "g_modrianblocks_properties_pkey" PRIMARY KEY ("id");

-- ----------------------------
-- Primary Key structure for table g_modrianblocks_levels
-- ----------------------------
ALTER TABLE "public"."g_modrianblocks_levels" ADD CONSTRAINT "g_modrianblocks_levels_pkey" PRIMARY KEY ("id");

-- ----------------------------
-- Primary Key structure for table g_modrianblocks_user
-- ----------------------------
ALTER TABLE "public"."g_modrianblocks_user" ADD CONSTRAINT "g_modrianblocks_pkey" PRIMARY KEY ("user_id");

-- ----------------------------
-- Primary Key structure for table g_modrianblocks_user_level_record
-- ----------------------------
ALTER TABLE "public"."g_modrianblocks_user_level_record" ADD CONSTRAINT "g_modrianblocks_cleared_levels_pkey" PRIMARY KEY ("user_id", "level_id");

-- ----------------------------
-- Primary Key structure for table g_modrianblocks_user_profile
-- ----------------------------
ALTER TABLE "public"."g_modrianblocks_user_profile" ADD CONSTRAINT "g_modrianblocks_user_copy1_pkey" PRIMARY KEY ("user_id");
