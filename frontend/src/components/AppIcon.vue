<script setup>
defineProps({ name: { type: String, required: true }, size: { type: [Number, String], default: 20 } })
const paths = {
  mail: 'M4 5h16v14H4z M4 6l8 6 8-6',
  shield: 'M12 3l8 3v5c0 5-4 8-8 10-4-2-8-5-8-10V6z M8 12l3 3 5-6',
  arrow: 'M4 12h15 M13 6l6 6-6 6',
  user: 'M20 21v-2a7 7 0 0 0-14 0v2 M12 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8',
  upload: 'M12 16V3 M7 8l5-5 5 5 M4 15v6h16v-6',
  logout: 'M9 4H4v16h5 M10 12h11 M16 7l5 5-5 5',
  check: 'M5 12l4 4L19 6',
  award: 'M12 3a6 6 0 1 0 0 12 6 6 0 0 0 0-12z M8 14l-2 7 6-3 6 3-2-7',
  globe: 'M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0 M3 12h18 M12 3c5 5 5 13 0 18-5-5-5-13 0-18',
  book: 'M12 6C9 3 5 3 3 4v15c3-1 6-1 9 2 3-3 6-3 9-2V4c-2-1-6-1-9 2z M12 6v15',
  refresh: 'M20 7v5h-5 M4 17v-5h5 M5 8a8 8 0 0 1 13-3l2 2 M4 17l2 2a8 8 0 0 0 13-3',
  info: 'M12 8h.01 M12 11v6 M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0',
  camera: 'M8 5l2-2h4l2 2h5v16H3V5z M16 12a4 4 0 1 1-8 0 4 4 0 0 1 8 0',
  order: 'M6 3h12v18l-3-2-3 2-3-2-3 2z M9 8h6 M9 12h6',
  package: 'M3 7l9-4 9 4v10l-9 4-9-4z M3 7l9 5 9-5 M12 12v9 M8 5l9 5',
  heart: 'M20.5 8.5c0 5-8.5 11-8.5 11s-8.5-6-8.5-11a4.5 4.5 0 0 1 8.5-2 4.5 4.5 0 0 1 8.5 2z',
  flag: 'M5 21V4 M5 5c5-4 9 4 15 0v10c-6 4-10-4-15 0',
}
</script>

<template>
  <svg :width="size" :height="size" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
    <path :d="paths[name] || paths.info" />
  </svg>
</template>
