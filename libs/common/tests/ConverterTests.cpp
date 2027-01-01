/**
 * PCP ToolKit
 * Copyright (C) 2026 VacancyoTP
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * @file ConverterTests.cpp
 * @brief 批量转换公共框架的可执行回归测试（独立 g++ 命令，见文件末尾注释）。
 */
#include <atomic>
#include <chrono>
#include <clocale>
#include <filesystem>
#include <fstream>
#include <iostream>
#include <string>
#include <vector>

#include "common/BatchConvert.h"
#include "common/Bytes.h"
#include "hotupdate/Base64.h"
#include "hotupdate/Converter.h"
#include "hotupdate/Crypto.h"
#include "rton/Converter.h"

namespace fs = std::filesystem;
using pcp::common::Bytes;

namespace {

int failures = 0;

void check(bool value, const std::string& what) {
    if (!value) {
        failures++;
        std::cerr << "FAIL: " << what << "\n";
    }
}

std::string hex(const Bytes& data) {
    static const char* digits = "0123456789abcdef";
    std::string out;
    out.reserve(data.size() * 2);
    for (auto b : data) {
        out += digits[b >> 4];
        out += digits[b & 15];
    }
    return out;
}

std::string S(const fs::path& p) { return p.u8string(); }

Bytes readFile(const fs::path& path) {
    std::ifstream f(path, std::ios::binary);
    return Bytes(std::istreambuf_iterator<char>(f), std::istreambuf_iterator<char>());
}

std::string readText(const fs::path& path) {
    Bytes data = readFile(path);
    return std::string(data.begin(), data.end());
}

void writeText(const fs::path& path, const std::string& text) {
    fs::create_directories(path.parent_path());
    std::ofstream f(path, std::ios::binary);
    f.write(text.data(), static_cast<std::streamsize>(text.size()));
}

void expectBytes(const fs::path& path, const std::string& expectedHex, const std::string& what) {
    const std::string actual = hex(readFile(path));
    check(actual == expectedHex, what + " bytes mismatch: " + actual);
}

void expectRton(const pcp::rton::TaskResult& r, const std::string& in, const std::string& out,
                bool ok, bool encrypted, const std::string& message, const std::string& what) {
    check(r.in == in, what + " in=" + r.in);
    check(r.out == out, what + " out=" + r.out);
    check(r.ok == ok, what + " ok");
    check(r.encrypted == encrypted, what + " encrypted");
    check(r.message == message, what + " message=" + r.message);
}

void expectHot(const pcp::hotupdate::TaskResult& r, const std::string& in, const std::string& out,
               bool ok, bool encoded, const std::string& message, const std::string& what) {
    check(r.in == in, what + " in=" + r.in);
    check(r.out == out, what + " out=" + r.out);
    check(r.ok == ok, what + " ok");
    check(r.encoded == encoded, what + " encoded");
    check(r.message == message, what + " message=" + r.message);
}

// 基准转换器生成的固定字节（与 md5 无关，均为确定性输出）。
const char* RTON_PLAIN = "52544f4e01000000900568656c6c6f9005776f726c6490016e242a90026f6b0190046c69737486fd03240124022403feff444f4e45";
const char* RTON_JSON_OUT = "7b0a20202268656c6c6f223a2022776f726c64222c0a2020226e223a2034322c0a2020226f6b223a20747275652c0a2020226c697374223a205b0a20202020312c0a20202020322c0a20202020330a20205d0a7d0a";
const char* RTON_ENC_JSON_OUT = "7b0a202022656e63727970746564223a2022736563726574220a7d0a";
const char* RTON_PLAIN_ENCRYPTED = "1000c1a9cecc3d23b7ffa08473909cf21fb5116eb432fd95d712b6ba449cf20a151d113ee28b4ffc4740d299e93063dbc7a003849665c01a83dcbd746ed56a403fb7cdcdfaafc24b5f3d";
const char* RTON_NESTED_ENCRYPTED = "1000f2c76799a8479d02979e6c9c7c072aa4400938f8cfb2a01f126dae92c99cb70b3ec2e41a2b36273e9bc444787dcc4952";
const char* RTON_ENC_UNENCRYPTED = "52544f4e010000009009656e637279707465649006736563726574ff444f4e45";
const char* RTON_ENC_ENCRYPTED = "10000d4ea5a5d0d43fdc40d860bedee751aaa3671c5a3e810209af9a4419b7d5e104dc6b4c6e81a47a667711872b16d8f027";
const char* RTON_NESTED_UNENCRYPTED = "52544f4e0100000090066e657374656486fd03240424052406feff444f4e45";
const char* HOT_PLAIN_ENCODED = "454141463668515046386b6b43364554374c724d32634943425836516f6859442f4672506c38486d58314e41626c56484933567574622f30622b416937704b743474383d";

const char* RTON_JSON = "{\"hello\":\"world\",\"n\":42,\"ok\":true,\"list\":[1,2,3]}\n";
const char* RTON_NESTED = "{\"nested\":[4,5,6]}\n";
const char* RTON_ENC_JSON = "{\"encrypted\":\"secret\"}\n";
const char* HOT_PLAIN = "{\"version\":1,\"name\":\"alpha\"}\n";
const char* HOT_PLAIN2 = "{\"version\":2,\"name\":\"beta\",\"long\":\"xxxxxxxxxxxxxxxxxxxxxxxxxxxxxx\"}\n";

std::string defaultHot(const std::string& plain) {
    return pcp::hotupdate::base64Encode(pcp::hotupdate::encryptData(Bytes(plain.begin(), plain.end()), ""));
}

std::string customHot(const std::string& plain, const std::string& key) {
    return pcp::hotupdate::base64Encode(pcp::hotupdate::encryptData(Bytes(plain.begin(), plain.end()), key));
}

struct Fixture {
    fs::path root;

    explicit Fixture(const char* name) {
        root = fs::temp_directory_path() /
               ("pcptoolkit_" + std::string(name) + "_" +
                std::to_string(std::chrono::steady_clock::now().time_since_epoch().count()));
        fs::create_directories(root);
    }
    ~Fixture() {
        std::error_code ec;
        fs::remove_all(root, ec);
    }
};

void testRtonScanAndBatch() {
    Fixture fx("rton_batch");
    const fs::path dir = fx.root / "rton_dir";
    writeText(dir / "a.json", RTON_JSON);
    pcp::rton::jsonToRton(S(dir / "a.json"), S(dir / "b.rton"), "", false);
    pcp::rton::jsonToRton(S(dir / "a.json"), S(dir / "e.rton"), "secret", true);
    writeText(dir / "note.txt", "plain");
    writeText(dir / "emptyfile.json", "");
    writeText(dir / "sub" / "d.json", RTON_NESTED);
    fs::create_directories(fx.root / "empty_dir");

    pcp::rton::ConvertOptions opt;
    opt.inputs = {S(dir)};
    const fs::path out1 = fx.root / "out_nonrec";
    opt.outDir = S(out1);
    std::vector<int> dones;
    std::vector<int> totals;
    const auto results = pcp::rton::RTONConverter(opt).run(
        [&](int done, int total, const pcp::rton::TaskResult&) {
            dones.push_back(done);
            totals.push_back(total);
        });
    check(results.size() == 4, "rton nonrec result count");
    if (results.size() == 4) {
        expectRton(results[0], S(dir / "a.json"), S(out1 / "a.RTON"), true, false, "", "nonrec[0]");
        expectRton(results[1], S(dir / "b.rton"), S(out1 / "b.json"), true, false, "", "nonrec[1]");
        expectRton(results[2], S(dir / "e.rton"), S(out1 / "e.json"), false, false, "convert.need_key", "nonrec[2]");
        expectRton(results[3], S(dir / "emptyfile.json"), S(out1 / "emptyfile.RTON"), false, false, "json.error_at", "nonrec[3]");
    }
    check((dones == std::vector<int>{1, 2, 3, 4}), "rton nonrec progress done");
    check((totals == std::vector<int>{4, 4, 4, 4}), "rton nonrec progress total");
    expectBytes(out1 / "a.RTON", RTON_PLAIN, "rton nonrec a.RTON");
    expectBytes(out1 / "b.json", RTON_JSON_OUT, "rton nonrec b.json");
    check(!fs::exists(out1 / "e.json"), "rton nonrec failed decode creates no output");
    check(!fs::exists(out1 / "note.txt") && !fs::exists(out1 / "sub"), "rton nonrec nonmatching skipped");

    opt.recursive = true;
    opt.key = "secret";
    const fs::path out2 = fx.root / "out_rec";
    opt.outDir = S(out2);
    std::vector<std::string> progress;
    const auto rec = pcp::rton::RTONConverter(opt).run(
        [&](int done, int total, const pcp::rton::TaskResult& r) {
            progress.push_back(std::to_string(done) + "/" + std::to_string(total) + "/" +
                               (r.ok ? "1" : "0") + "/" + (r.encrypted ? "1" : "0") + "/" + r.in);
        });
    check(rec.size() == 5, "rton rec result count");
    if (rec.size() == 5) {
        expectRton(rec[0], S(dir / "a.json"), S(out2 / "a.RTON"), true, true, "", "rec[0]");
        expectRton(rec[1], S(dir / "b.rton"), S(out2 / "b.json"), true, false, "", "rec[1]");
        expectRton(rec[2], S(dir / "e.rton"), S(out2 / "e.json"), true, false, "", "rec[2]");
        expectRton(rec[3], S(dir / "emptyfile.json"), S(out2 / "emptyfile.RTON"), false, false, "json.error_at", "rec[3]");
        expectRton(rec[4], S(dir / "sub" / "d.json"), S(out2 / "sub" / "d.RTON"), true, true, "", "rec[4]");
    }
    check(progress.size() == 5 && progress[0] == "1/5/1/1/" + S(dir / "a.json") &&
              progress[4] == "5/5/1/1/" + S(dir / "sub" / "d.json"),
          "rton rec progress sequence");
    expectBytes(out2 / "a.RTON", RTON_PLAIN_ENCRYPTED, "rton rec encrypted a.RTON");
    expectBytes(out2 / "b.json", RTON_JSON_OUT, "rton rec b.json");
    expectBytes(out2 / "e.json", RTON_JSON_OUT, "rton rec e.json");
    expectBytes(out2 / "sub" / "d.RTON", RTON_NESTED_ENCRYPTED, "rton rec nested d.RTON");
    check(!fs::exists(out2 / "sub" / "d.json"), "rton rec keeps RTON extension casing");

    pcp::rton::ConvertOptions emptyOpt;
    emptyOpt.inputs = {S(fx.root / "empty_dir")};
    emptyOpt.recursive = true;
    emptyOpt.outDir = S(fx.root / "out_empty");
    int emptyEvents = 0;
    const auto empty = pcp::rton::RTONConverter(emptyOpt).run(
        [&](int, int, const pcp::rton::TaskResult&) { emptyEvents++; });
    check(empty.empty() && emptyEvents == 0, "rton empty dir produces no results or callbacks");
}

void testRtonDirectErrorsAndCancel() {
    Fixture fx("rton_direct");
    const fs::path direct = fx.root / "direct";
    writeText(direct / "enc.json", RTON_ENC_JSON);
    writeText(direct / "second.json", RTON_NESTED);
    pcp::rton::jsonToRton(S(direct / "enc.json"), S(direct / "e.rton"), "secret", true);
    writeText(direct / "note.txt", "plain text");
    writeText(direct / "forced.txt", RTON_NESTED);
    writeText(fx.root / "blocked", "file");

    pcp::rton::ConvertOptions opt;
    opt.inputs = {S(fx.root / "missing.json"), S(direct / "note.txt"), S(direct / "forced.txt"),
                  S(direct / "enc.json"), S(direct / "e.rton")};
    const fs::path out = fx.root / "out_errors";
    opt.outDir = S(out);
    std::vector<int> dones;
    const auto results = pcp::rton::RTONConverter(opt).run(
        [&](int done, int total, const pcp::rton::TaskResult&) {
            check(total == 5, "rton direct total includes invalid");
            dones.push_back(done);
        });
    check(results.size() == 5, "rton direct result count");
    if (results.size() == 5) {
        expectRton(results[0], S(fx.root / "missing.json"), "", false, false, "batch.path_not_found", "direct invalid[0]");
        expectRton(results[1], S(direct / "note.txt"), "", false, false, "batch.skip_unknown_ext", "direct invalid[1]");
        expectRton(results[2], S(direct / "forced.txt"), "", false, false, "batch.skip_unknown_ext", "direct invalid[2]");
        expectRton(results[3], S(direct / "enc.json"), S(out / "enc.RTON"), true, false, "", "direct[3]");
        expectRton(results[4], S(direct / "e.rton"), S(out / "e.json"), false, false, "convert.need_key", "direct[4]");
    }
    check((dones == std::vector<int>{1, 2, 3, 4, 5}), "rton direct progress done");
    expectBytes(out / "enc.RTON", RTON_ENC_UNENCRYPTED, "rton direct enc.RTON");
    check(!fs::exists(out / "e.json"), "rton direct missing key writes nothing");

    pcp::rton::ConvertOptions forced;
    forced.inputs = {S(direct / "forced.txt")};
    forced.outDir = S(fx.root / "out_forced");
    forced.mode = 'e';
    const auto forcedResults = pcp::rton::RTONConverter(forced).run();
    check(forcedResults.size() == 1 && forcedResults[0].ok, "rton forced encode unknown ext");
    if (forcedResults.size() == 1) {
        expectRton(forcedResults[0], S(direct / "forced.txt"), S(fx.root / "out_forced" / "forced.RTON"),
                   true, false, "", "forced[0]");
    }
    expectBytes(fx.root / "out_forced" / "forced.RTON", RTON_NESTED_UNENCRYPTED, "rton forced output");

    pcp::rton::ConvertOptions keyed;
    keyed.inputs = {S(direct / "e.rton")};
    keyed.outDir = S(fx.root / "out_keyed");
    keyed.key = "secret";
    const auto keyedResults = pcp::rton::RTONConverter(keyed).run();
    check(keyedResults.size() == 1 && keyedResults[0].ok && !keyedResults[0].encrypted,
          "rton decode encrypted success");
    expectBytes(fx.root / "out_keyed" / "e.json", RTON_ENC_JSON_OUT, "rton keyed e.json");

    pcp::rton::ConvertOptions encodeKeyed;
    encodeKeyed.inputs = {S(direct / "enc.json")};
    encodeKeyed.outDir = S(fx.root / "out_encode_keyed");
    encodeKeyed.key = "secret";
    const auto encodeKeyedResults = pcp::rton::RTONConverter(encodeKeyed).run();
    check(encodeKeyedResults.size() == 1 && encodeKeyedResults[0].ok && encodeKeyedResults[0].encrypted,
          "rton encode with key success");
    expectBytes(fx.root / "out_encode_keyed" / "enc.RTON", RTON_ENC_ENCRYPTED, "rton keyed enc.RTON");

    pcp::rton::ConvertOptions preCancel;
    preCancel.inputs = {S(direct / "enc.json"), S(fx.root / "missing.json"), S(direct / "note.txt")};
    preCancel.outDir = S(fx.root / "out_cancel_pre");
    std::atomic<bool> cancel{true};
    int preEvents = 0;
    const auto preResults = pcp::rton::RTONConverter(preCancel).run(
        [&](int, int, const pcp::rton::TaskResult&) { preEvents++; }, &cancel);
    check(preResults.size() == 2 && preEvents == 2, "rton preset cancel reports invalid only");
    if (preResults.size() == 2) {
        expectRton(preResults[0], S(fx.root / "missing.json"), "", false, false, "batch.path_not_found", "preCancel[0]");
        expectRton(preResults[1], S(direct / "note.txt"), "", false, false, "batch.skip_unknown_ext", "preCancel[1]");
    }
    check(!fs::exists(fx.root / "out_cancel_pre"), "rton preset cancel skips valid tasks");

    pcp::rton::ConvertOptions midCancel;
    midCancel.inputs = {S(direct / "enc.json"), S(direct / "second.json")};
    midCancel.outDir = S(fx.root / "out_cancel_mid");
    std::atomic<bool> mid{false};
    int midEvents = 0;
    const auto midResults = pcp::rton::RTONConverter(midCancel).run(
        [&](int done, int, const pcp::rton::TaskResult&) {
            midEvents++;
            if (done == 1) mid.store(true);
        }, &mid);
    check(midResults.size() == 1 && midEvents == 1 && midResults[0].ok, "rton cancels at task boundary");
    check(fs::exists(fx.root / "out_cancel_mid" / "enc.RTON"), "rton first task output kept after cancel");
    check(!fs::exists(fx.root / "out_cancel_mid" / "second.RTON"), "rton second task not run after cancel");

    pcp::rton::ConvertOptions blocked;
    blocked.inputs = {S(direct / "enc.json"), S(direct / "second.json")};
    blocked.outDir = S(fx.root / "blocked");
    const auto blockedResults = pcp::rton::RTONConverter(blocked).run();
    check(blockedResults.size() == 2 && !blockedResults[0].ok && !blockedResults[1].ok &&
              !blockedResults[0].message.empty() && !blockedResults[1].message.empty(),
          "rton directory creation failure captured per task");
}

void testHotUpdateScanMarkersAndErrors() {
    Fixture fx("hot_batch");
    const fs::path dir = fx.root / "hot_dir";
    writeText(dir / "plain.json", HOT_PLAIN);
    writeText(dir / "update.txt", defaultHot(HOT_PLAIN2));
    writeText(dir / "noise.txt", "hello");
    writeText(dir / "blank.txt", "  \n\t");
    writeText(dir / "bad.txt", "!!!not-base64!!!");
    writeText(dir / "sub" / "deep.json", HOT_PLAIN2);
    writeText(dir / "sub" / "deepup.txt", defaultHot(HOT_PLAIN));

    pcp::hotupdate::ConvertOptions opt;
    opt.inputs = {S(dir)};
    const fs::path out = fx.root / "out_nonrec";
    opt.outDir = S(out);
    std::vector<int> dones;
    const auto results = pcp::hotupdate::runConversion(
        opt, [&](int done, int total, const pcp::hotupdate::TaskResult&) {
            check(total == 2, "hot nonrec total skips non-convertible files");
            dones.push_back(done);
        });
    check(results.size() == 2, "hot nonrec result count");
    if (results.size() == 2) {
        expectHot(results[0], S(dir / "plain.json"), S(out / "plain.json"), true, true, "", "hot nonrec[0]");
        expectHot(results[1], S(dir / "update.txt"), S(out / "update.json"), true, false, "", "hot nonrec[1]");
    }
    check((dones == std::vector<int>{1, 2}), "hot nonrec progress done");
    expectBytes(out / "plain.json", HOT_PLAIN_ENCODED, "hot nonrec plain.json");
    check(readText(out / "update.json") == HOT_PLAIN2, "hot nonrec decode content");

    const fs::path mdir = fx.root / "hot_marker";
    writeText(mdir / "data.json~~~", HOT_PLAIN);
    writeText(mdir / "keep.json", HOT_PLAIN2);
    writeText(mdir / "packed~", defaultHot(HOT_PLAIN2));
    pcp::hotupdate::ConvertOptions marker;
    marker.inputs = {S(mdir)};
    marker.outDir = S(fx.root / "out_marker");
    const auto markerResults = pcp::hotupdate::runConversion(marker);
    check(markerResults.size() == 3, "hot marker result count");
    if (markerResults.size() == 3) {
        expectHot(markerResults[0], S(mdir / "data.json~~~"), S(fx.root / "out_marker" / "data.json"), true, true, "", "marker[0]");
        expectHot(markerResults[1], S(mdir / "keep.json"), S(fx.root / "out_marker" / "keep.json"), true, true, "", "marker[1]");
        expectHot(markerResults[2], S(mdir / "packed~"), S(fx.root / "out_marker" / "packed.json"), true, false, "", "marker[2]");
    }
    expectBytes(fx.root / "out_marker" / "data.json", HOT_PLAIN_ENCODED, "hot marker stripped encode");
    check(readText(fx.root / "out_marker" / "packed.json") == HOT_PLAIN2, "hot marker stripped decode");

    const fs::path customDir = fx.root / "hot_custom";
    const std::string key = "secret-hot";
    writeText(customDir / "secret.json", HOT_PLAIN);
    writeText(customDir / "secret.txt", customHot(HOT_PLAIN2, key));
    writeText(customDir / "sub" / "nested.json", HOT_PLAIN2);
    pcp::hotupdate::ConvertOptions custom;
    custom.inputs = {S(customDir)};
    custom.outDir = S(fx.root / "out_custom");
    custom.recursive = true;
    custom.key = key;
    const auto customResults = pcp::hotupdate::runConversion(custom);
    check(customResults.size() == 3, "hot custom recursive count");
    if (customResults.size() == 3) {
        expectHot(customResults[0], S(customDir / "secret.json"), S(fx.root / "out_custom" / "secret.json"), true, true, "", "custom[0]");
        expectHot(customResults[1], S(customDir / "secret.txt"), S(fx.root / "out_custom" / "secret.json"), true, false, "", "custom[1]");
        expectHot(customResults[2], S(customDir / "sub" / "nested.json"), S(fx.root / "out_custom" / "sub" / "nested.json"), true, true, "", "custom[2]");
    }
    check(readText(fx.root / "out_custom" / "secret.json") == HOT_PLAIN2, "hot custom same-name collision order");
    check(readText(fx.root / "out_custom" / "sub" / "nested.json") == customHot(HOT_PLAIN2, key), "hot custom nested custom-key encode");

    pcp::hotupdate::ConvertOptions direct;
    direct.inputs = {S(dir / "noise.txt"), S(fx.root / "missing.txt"), S(dir / "blank.txt"),
                     S(dir / "bad.txt"), S(dir / "plain.json"), S(dir / "update.txt")};
    direct.outDir = S(fx.root / "out_direct");
    const auto directResults = pcp::hotupdate::runConversion(direct);
    check(directResults.size() == 6, "hot direct result count");
    if (directResults.size() == 6) {
        expectHot(directResults[0], S(dir / "noise.txt"), "", false, false, "hotupdate.not_convertible", "hot direct[0]");
        expectHot(directResults[1], S(fx.root / "missing.txt"), "", false, false, "batch.path_not_found", "hot direct[1]");
        expectHot(directResults[2], S(dir / "blank.txt"), "", false, false, "hotupdate.not_convertible", "hot direct[2]");
        expectHot(directResults[3], S(dir / "bad.txt"), "", false, false, "hotupdate.not_convertible", "hot direct[3]");
        expectHot(directResults[4], S(dir / "plain.json"), S(fx.root / "out_direct" / "plain.json"), true, true, "", "hot direct[4]");
        expectHot(directResults[5], S(dir / "update.txt"), S(fx.root / "out_direct" / "update.json"), true, false, "", "hot direct[5]");
    }
    expectBytes(fx.root / "out_direct" / "plain.json", HOT_PLAIN_ENCODED, "hot direct encoded bytes");
    check(readText(fx.root / "out_direct" / "update.json") == HOT_PLAIN2, "hot direct decoded bytes");

    pcp::hotupdate::ConvertOptions forced;
    forced.inputs = {S(dir / "plain.json")};
    forced.outDir = S(fx.root / "out_forced");
    forced.mode = 1;
    const auto forcedResults = pcp::hotupdate::runConversion(forced);
    check(forcedResults.size() == 1, "hot forced decode result count");
    if (forcedResults.size() == 1) {
        expectHot(forcedResults[0], S(dir / "plain.json"), S(fx.root / "out_forced" / "plain.json"),
                  false, false, "hotupdate.decode_failed", "hot forced[0]");
    }
    check(!fs::exists(fx.root / "out_forced" / "plain.json"), "hot forced decode failure creates no file");
}

void testHotUpdateInPlaceAndCancel() {
    Fixture fx("hot_cancel");
    const fs::path inplace = fx.root / "inplace";
    writeText(inplace / "plain.json", HOT_PLAIN);
    writeText(inplace / "update.txt", defaultHot(HOT_PLAIN2));
    pcp::hotupdate::ConvertOptions opt;
    opt.inputs = {S(inplace)};
    const auto results = pcp::hotupdate::runConversion(opt);
    check(results.size() == 2, "hot in-place count");
    expectBytes(inplace / "plain.json", HOT_PLAIN_ENCODED, "hot in-place rewrites same-named encoded output");
    check(readText(inplace / "update.json") == HOT_PLAIN2, "hot in-place sibling decoded output");

    const fs::path dir = fx.root / "cancel_src";
    writeText(dir / "plain.json", HOT_PLAIN);
    writeText(dir / "update.txt", defaultHot(HOT_PLAIN2));
    pcp::hotupdate::ConvertOptions pre;
    pre.inputs = {S(dir / "plain.json"), S(fx.root / "missing.txt"), S(dir / "noise.txt")};
    writeText(dir / "noise.txt", "hello");
    pre.outDir = S(fx.root / "out_pre");
    std::atomic<bool> cancel{true};
    std::vector<int> preDone;
    const auto preResults = pcp::hotupdate::runConversion(
        pre, [&](int done, int total, const pcp::hotupdate::TaskResult&) {
            check(total == 3, "hot pre-cancel total includes invalid");
            preDone.push_back(done);
        }, &cancel);
    check(preResults.size() == 2 && (preDone == std::vector<int>{1, 2}), "hot preset cancel invalid only");
    if (preResults.size() == 2) {
        expectHot(preResults[0], S(fx.root / "missing.txt"), "", false, false, "batch.path_not_found", "hot preCancel[0]");
        expectHot(preResults[1], S(dir / "noise.txt"), "", false, false, "hotupdate.not_convertible", "hot preCancel[1]");
    }
    check(!fs::exists(fx.root / "out_pre"), "hot preset cancel skips valid tasks");

    pcp::hotupdate::ConvertOptions mid;
    mid.inputs = {S(dir / "plain.json"), S(dir / "update.txt")};
    mid.outDir = S(fx.root / "out_mid");
    std::atomic<bool> midCancel{false};
    int midEvents = 0;
    const auto midResults = pcp::hotupdate::runConversion(
        mid, [&](int done, int, const pcp::hotupdate::TaskResult&) {
            midEvents++;
            if (done == 1) midCancel.store(true);
        }, &midCancel);
    check(midResults.size() == 1 && midEvents == 1 && midResults[0].ok && midResults[0].encoded,
          "hot cancel at task boundary");
    check(fs::exists(fx.root / "out_mid" / "plain.json") && !fs::exists(fx.root / "out_mid" / "update.json"),
          "hot cancel keeps prior output and skips next task");

    pcp::hotupdate::ConvertOptions empty;
    empty.inputs = {S(fx.root / "empty_dir")};
    fs::create_directories(fx.root / "empty_dir");
    empty.recursive = true;
    empty.outDir = S(fx.root / "out_empty");
    int emptyEvents = 0;
    const auto emptyResults = pcp::hotupdate::runConversion(
        empty, [&](int, int, const pcp::hotupdate::TaskResult&) { emptyEvents++; });
    check(emptyResults.empty() && emptyEvents == 0, "hot empty dir produces no results or callbacks");
}

void testUnicodeDirectoryAndScanOrder() {
    Fixture fx("unicode");
    const fs::path dir = fx.root / L"unicode" / L"\u4e2d\u6587 \u76ee\u5f55";
    writeText(dir / L"\u6570\u636e.json", RTON_JSON);
    pcp::rton::ConvertOptions opt;
    opt.inputs = {S(dir)};
    opt.recursive = true;
    const fs::path out = fx.root / "out_unicode";
    opt.outDir = S(out);
    std::vector<int> totals;
    const auto results = pcp::rton::RTONConverter(opt).run(
        [&](int done, int total, const pcp::rton::TaskResult&) {
            check(done == 1, "unicode progress done");
            totals.push_back(total);
        });
    check(results.size() == 1 && (totals == std::vector<int>{1}), "unicode dir result/progress");
    if (results.size() == 1) {
        expectRton(results[0], S(dir / L"\u6570\u636e.json"), S(out / L"\u6570\u636e.RTON"),
                   true, false, "", "unicode[0]");
    }
    expectBytes(out / L"\u6570\u636e.RTON", RTON_PLAIN, "unicode output bytes");
}

}  // namespace

// 独立运行（工作目录为仓库根目录，zlib 头/库可用）：
// g++ -std=c++17 -O2 -Wall -Wextra -I libs/common/include -I libs/rton/include
//   -I libs/hotupdate/include libs/common/tests/ConverterTests.cpp libs/common/src/*.cpp
//   libs/rton/src/*.cpp libs/hotupdate/src/*.cpp -lz -o build/testwork/converter_tests
//   && build/testwork/converter_tests
int main() {
#ifdef _WIN32
    std::setlocale(LC_ALL, ".UTF-8");
#else
    std::setlocale(LC_ALL, "");
#endif
    testRtonScanAndBatch();
    testRtonDirectErrorsAndCancel();
    testHotUpdateScanMarkersAndErrors();
    testHotUpdateInPlaceAndCancel();
    testUnicodeDirectoryAndScanOrder();
    if (failures == 0) {
        std::cout << "all converter tests passed\n";
        return 0;
    }
    std::cerr << failures << " converter test checks failed\n";
    return 1;
}
