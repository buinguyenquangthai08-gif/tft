use std::ffi::c_void;
use std::panic::catch_unwind;

use crate::data::{get_global_brain, init_global_brain, parse_game_state};
use crate::solver::evaluate_state_to_json;
use crate::vip_tools::{calculate_roll_odds, predict_next_opponents};

type JniEnv = *mut *const *const c_void;
type JObject = *mut c_void;
type JByteArray = *mut c_void;
type JSize = i32;

// Exact verified JNINativeInterface_ vtable slot indices (checked against OpenJDK jni.h):
// 171: GetArrayLength(JNIEnv*, jarray) -> jsize
// 176: NewByteArray(JNIEnv*, jsize) -> jbyteArray
// 200: GetByteArrayRegion(JNIEnv*, jbyteArray, jsize, jsize, jbyte*)
// 208: SetByteArrayRegion(JNIEnv*, jbyteArray, jsize, jsize, const jbyte*)
const IDX_GET_ARRAY_LENGTH: usize = 171;
const IDX_NEW_BYTE_ARRAY: usize = 176;
const IDX_GET_BYTE_ARRAY_REGION: usize = 200;
const IDX_SET_BYTE_ARRAY_REGION: usize = 208;

unsafe fn read_jbyte_array(env: JniEnv, arr: JByteArray) -> Result<String, String> {
    if arr.is_null() {
        return Ok(String::new());
    }
    let vtbl = *env;
    let get_len: unsafe extern "system" fn(JniEnv, JByteArray) -> JSize =
        std::mem::transmute(*vtbl.add(IDX_GET_ARRAY_LENGTH));
    let get_region: unsafe extern "system" fn(JniEnv, JByteArray, JSize, JSize, *mut u8) =
        std::mem::transmute(*vtbl.add(IDX_GET_BYTE_ARRAY_REGION));

    let len = get_len(env, arr);
    if len <= 0 {
        return Ok(String::new());
    }
    let mut buf = vec![0u8; len as usize];
    get_region(env, arr, 0, len, buf.as_mut_ptr());
    String::from_utf8(buf).map_err(|e| format!("invalid utf8: {}", e))
}

unsafe fn write_jbyte_array(env: JniEnv, s: &str) -> JByteArray {
    let vtbl = *env;
    let new_arr: unsafe extern "system" fn(JniEnv, JSize) -> JByteArray =
        std::mem::transmute(*vtbl.add(IDX_NEW_BYTE_ARRAY));
    let set_region: unsafe extern "system" fn(JniEnv, JByteArray, JSize, JSize, *const u8) =
        std::mem::transmute(*vtbl.add(IDX_SET_BYTE_ARRAY_REGION));

    let bytes = s.as_bytes();
    let len = bytes.len() as JSize;
    let out = new_arr(env, len);
    if !out.is_null() && len > 0 {
        set_region(env, out, 0, len, bytes.as_ptr());
    }
    out
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_tftcompanion_overlay_nativecore_NativeTftCore_initBrainNative(
    env: JniEnv,
    _cls: JObject,
    static_utf8: JByteArray,
    meta_utf8: JByteArray,
) -> u8 {
    let res = catch_unwind(|| {
        let s = read_jbyte_array(env, static_utf8)?;
        let m = read_jbyte_array(env, meta_utf8)?;
        init_global_brain(&s, &m)
    });
    match res {
        Ok(Ok(())) => 1,
        _ => 0,
    }
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_tftcompanion_overlay_nativecore_NativeTftCore_evaluateStateNative(
    env: JniEnv,
    _cls: JObject,
    state_utf8: JByteArray,
) -> JByteArray {
    let res = catch_unwind(|| -> String {
        let Some(brain) = get_global_brain() else {
            return "{\"error\":\"brain_not_initialized\"}".to_string();
        };
        let state_json = match read_jbyte_array(env, state_utf8) {
            Ok(s) => s,
            Err(e) => return format!("{{\"error\":\"{}\"}}", e),
        };
        let state = match parse_game_state(&state_json) {
            Ok(st) => st,
            Err(e) => return format!("{{\"error\":\"{}\"}}", e.replace('"', "'")),
        };
        evaluate_state_to_json(&state, brain)
    });
    let payload = res.unwrap_or_else(|_| "{\"error\":\"rust_panic\"}".to_string());
    write_jbyte_array(env, &payload)
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_tftcompanion_overlay_nativecore_NativeTftCore_calcRollOddsNative(
    env: JniEnv,
    _cls: JObject,
    level: i32,
    cost: i32,
    target_copies: i32,
    owned_copies: i32,
    contested_copies: i32,
    gold_to_roll: i32,
) -> JByteArray {
    let res = catch_unwind(|| -> String {
        let Some(brain) = get_global_brain() else {
            return "{\"error\":\"brain_not_initialized\"}".to_string();
        };
        let r = calculate_roll_odds(
            level as u8,
            cost as u8,
            target_copies as u8,
            owned_copies,
            contested_copies,
            gold_to_roll,
            &brain.roll_odds,
        );
        format!(
            "{{\"level\":{},\"cost\":{},\"chancePercent\":{:.2},\"goldFor50\":{},\"goldFor80\":{},\"remainingInBag\":{},\"costSlotOddPercent\":{}}}",
            r.level, r.cost, r.chance_percent, r.gold_for_50, r.gold_for_80, r.remaining_in_bag, r.cost_slot_odd_percent
        )
    });
    let payload = res.unwrap_or_else(|_| "{\"error\":\"rust_panic\"}".to_string());
    write_jbyte_array(env, &payload)
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_tftcompanion_overlay_nativecore_NativeTftCore_predictMatchupsNative(
    env: JniEnv,
    _cls: JObject,
    req_utf8: JByteArray,
) -> JByteArray {
    let res = catch_unwind(|| -> String {
        let raw = match read_jbyte_array(env, req_utf8) {
            Ok(s) => s,
            Err(_) => return "[]".to_string(),
        };
        let val = match crate::json::parse_json(&raw) {
            Ok(v) => v,
            Err(_) => return "[]".to_string(),
        };
        let alive: Vec<i32> = val
            .get("alive")
            .and_then(|v| v.as_arr())
            .map(|a| a.iter().filter_map(|x| x.as_i64().map(|n| n as i32)).collect())
            .unwrap_or_default();
        let recent: Vec<i32> = val
            .get("recent")
            .and_then(|v| v.as_arr())
            .map(|a| a.iter().filter_map(|x| x.as_i64().map(|n| n as i32)).collect())
            .unwrap_or_default();
        let out = predict_next_opponents(&alive, &recent);
        let nums: Vec<String> = out.iter().map(|n| n.to_string()).collect();
        format!("[{}]", nums.join(","))
    });
    let payload = res.unwrap_or_else(|_| "[]".to_string());
    write_jbyte_array(env, &payload)
}
