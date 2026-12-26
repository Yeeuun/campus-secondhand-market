<template>
  <div class="b-select" :class="[{ 'is-disabled': disabled, 'is-empty': modelValue === null || modelValue === undefined || modelValue === '' }]">
    <select
      class="b-select__control"
      :value="modelValue"
      :disabled="disabled"
      :aria-label="ariaLabel"
      @change="onChange"
    >
      <option
        v-for="opt in options"
        :key="String(opt.value)"
        :value="opt.value"
        :disabled="opt.disabled"
        :hidden="opt.hidden"
      >
        {{ opt.label }}
      </option>
    </select>
    <span class="b-select__arrow" aria-hidden="true"></span>
  </div>
</template>

<script setup>
/**
 * 统一下拉选择组件：抹平浏览器原生 select 的外观差异，
 * 用于 B 模块的商品分类、成色等选择场景。
 * v-model 直接绑定业务值（可为 null / number / string）。
 */
const props = defineProps({
  modelValue: { type: [String, Number, null], default: null },
  /**
   * [{ value, label, disabled?, hidden? }]
   * hidden 用于占位项：只作为未选择时的展示文字，不在展开列表里出现。
   */
  options: { type: Array, default: () => [] },
  disabled: { type: Boolean, default: false },
  ariaLabel: { type: String, default: '' }
})
const emit = defineEmits(['update:modelValue', 'change'])

function onChange(event) {
  const index = event.target.selectedIndex
  const opt = props.options[index]
  const value = opt ? opt.value : null
  emit('update:modelValue', value)
  emit('change', value)
}
</script>

<style scoped>
.b-select {
  position: relative;
  display: block;
  width: 100%;
}

.b-select__control {
  box-sizing: border-box;
  width: 100%;
  min-height: 44px;
  padding: 10px 36px 10px 12px;
  font-family: inherit;
  font-size: 14px;
  color: #0f172a;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  outline: none;
  cursor: pointer;
  appearance: none;
  -webkit-appearance: none;
  transition: background 0.18s, border-color 0.18s, box-shadow 0.18s;
}

.b-select__control:hover:not(:disabled) {
  border-color: #cbd5e1;
}

.b-select__control:focus {
  background: #fff;
  border-color: #a5b4fc;
  box-shadow: 0 0 0 3px rgba(79, 70, 229, 0.12);
}

.b-select.is-disabled .b-select__control {
  color: #94a3b8;
  background: #f1f5f9;
  cursor: not-allowed;
}

.b-select.is-empty .b-select__control {
  color: #a3aebf;
}

.b-select__arrow {
  position: absolute;
  top: 50%;
  right: 14px;
  width: 8px;
  height: 8px;
  margin-top: -6px;
  pointer-events: none;
  border-right: 1.6px solid #94a3b8;
  border-bottom: 1.6px solid #94a3b8;
  transform: rotate(45deg);
}
</style>