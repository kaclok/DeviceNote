/*
 Navicat Premium Data Transfer

 Source Server         : 线上-检修记录
 Source Server Type    : PostgreSQL
 Source Server Version : 170002 (170002)
 Source Host           : 10.8.54.24:5432
 Source Catalog        : game
 Source Schema         : public

 Target Server Type    : PostgreSQL
 Target Server Version : 170002 (170002)
 File Encoding         : 65001

 Date: 05/12/2026 17:58:51
*/


-- ----------------------------
-- Table structure for g_modrianblocks_block
-- ----------------------------
DROP TABLE IF EXISTS "g_modrianblocks_block";
CREATE TABLE "g_modrianblocks_block" (
  "id" int2 NOT NULL DEFAULT 8,
  "w" int2 NOT NULL,
  "h" int2 NOT NULL,
  "color" varchar(7) COLLATE "pg_catalog"."default" NOT NULL,
  "is_fixed" bool NOT NULL
)
;
COMMENT ON COLUMN "g_modrianblocks_block"."id" IS '11个块的id';
COMMENT ON COLUMN "g_modrianblocks_block"."w" IS '块宽度';
COMMENT ON COLUMN "g_modrianblocks_block"."h" IS '块高度';
COMMENT ON COLUMN "g_modrianblocks_block"."color" IS '块颜色';
COMMENT ON COLUMN "g_modrianblocks_block"."is_fixed" IS '块是否固定到棋盘上';

-- ----------------------------
-- Records of g_modrianblocks_block
-- ----------------------------
BEGIN;
INSERT INTO "g_modrianblocks_block" ("id", "w", "h", "color", "is_fixed") VALUES (1, 1, 1, '#111111', 't'), (2, 1, 2, '#111111', 't'), (3, 1, 3, '#111111', 't'), (4, 1, 4, '#e67e22', 'f'), (5, 1, 5, '#10b981', 'f'), (6, 2, 2, '#f472b6', 'f'), (7, 2, 3, '#ef4444', 'f'), (8, 2, 4, '8b5cf6', 'f'), (9, 2, 5, '#facc15', 'f'), (10, 3, 3, '#22c55e', 'f'), (11, 3, 4, '#3b82f6', 'f');
COMMIT;

-- ----------------------------
-- Table structure for g_modrianblocks_properties
-- ----------------------------
DROP TABLE IF EXISTS "g_modrianblocks_properties";
CREATE TABLE "g_modrianblocks_properties" (
  "w" int2 NOT NULL DEFAULT 8,
  "h" int4 NOT NULL DEFAULT 8
)
;

-- ----------------------------
-- Records of g_modrianblocks_properties
-- ----------------------------
BEGIN;
INSERT INTO "g_modrianblocks_properties" ("w", "h") VALUES (8, 8);
COMMIT;

-- ----------------------------
-- Table structure for g_modrianblocks_user
-- ----------------------------
DROP TABLE IF EXISTS "g_modrianblocks_user";
CREATE TABLE "g_modrianblocks_user" (
  "user_id" varchar(50) COLLATE "pg_catalog"."default" NOT NULL,
  "user_name" varchar(20) COLLATE "pg_catalog"."default" NOT NULL,
  "user_pwd" varchar(40) COLLATE "pg_catalog"."default" NOT NULL,
  "user_pwd_update_at" timestamp(6),
  "user_create_at" timestamp(6) NOT NULL DEFAULT now()
)
;

-- ----------------------------
-- Records of g_modrianblocks_user
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for g_modrianblocks_user_level_record
-- ----------------------------
DROP TABLE IF EXISTS "g_modrianblocks_user_level_record";
CREATE TABLE "g_modrianblocks_user_level_record" (
  "user_id" varchar(50) COLLATE "pg_catalog"."default" NOT NULL,
  "level_id" int4 NOT NULL,
  "cleared_at" timestamp(6) NOT NULL,
  "updated_at" timestamp(6) NOT NULL DEFAULT now()
)
;

-- ----------------------------
-- Records of g_modrianblocks_user_level_record
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for g_modrianblocks_user_profile
-- ----------------------------
DROP TABLE IF EXISTS "g_modrianblocks_user_profile";
CREATE TABLE "g_modrianblocks_user_profile" (
  "user_id" varchar(50) COLLATE "pg_catalog"."default" NOT NULL,
  "last_attempt_level_id" int4 NOT NULL DEFAULT 1,
  "last_update_at" timestamp(6) NOT NULL DEFAULT now()
)
;

-- ----------------------------
-- Records of g_modrianblocks_user_profile
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Primary Key structure for table g_modrianblocks_block
-- ----------------------------
ALTER TABLE "g_modrianblocks_block" ADD CONSTRAINT "g_modrianblocks_block_pkey" PRIMARY KEY ("id");

-- ----------------------------
-- Primary Key structure for table g_modrianblocks_user
-- ----------------------------
ALTER TABLE "g_modrianblocks_user" ADD CONSTRAINT "g_modrianblocks_pkey" PRIMARY KEY ("user_id");

-- ----------------------------
-- Primary Key structure for table g_modrianblocks_user_level_record
-- ----------------------------
ALTER TABLE "g_modrianblocks_user_level_record" ADD CONSTRAINT "g_modrianblocks_cleared_levels_pkey" PRIMARY KEY ("user_id", "level_id");

-- ----------------------------
-- Primary Key structure for table g_modrianblocks_user_profile
-- ----------------------------
ALTER TABLE "g_modrianblocks_user_profile" ADD CONSTRAINT "g_modrianblocks_user_copy1_pkey" PRIMARY KEY ("user_id");
