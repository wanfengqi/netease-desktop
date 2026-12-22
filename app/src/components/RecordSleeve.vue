<script setup lang="ts">
import Cover from './Cover.vue';
defineProps<{src?:string; playing?:boolean}>();
</script>
<template>
  <div class="sleeve" aria-hidden="true">
    <div class="record" :class="{playing}">
      <Cover v-if="src" class="label" :src="src" :size="0" :radius="999"/>
    </div>
    <Cover v-if="src" class="jacket" :src="src" :size="0" :radius="7" fallback-icon="album"/>
  </div>
</template>
<style scoped>
.sleeve{position:relative;height:100%;aspect-ratio:1/1;flex:none;isolation:isolate}
.record{position:absolute;inset:1%;border-radius:50%;box-shadow:0 10px 18px #0005,0 0 0 1px #000b,inset 0 0 0 2px #fff2;background:
 radial-gradient(circle,transparent 66%,#09090b 68%,#18181b 69%,#070708 70%),
 repeating-radial-gradient(#0003 0 .7px,#ffffff09 .9px 1.3px,#0000 1.5px 2.4px),
 conic-gradient(from 15deg,#08080a,#29292c 9%,#101012 16%,#09090b 24%,#444449 34%,#101012 42%,#070709 50%,#29292c 59%,#111114 66%,#0a0a0c 74%,#414144 84%,#0d0d0f 94%,#08080a);
 display:grid;place-items:center}
.record:has(+ .jacket){left:54%;right:-52%}
.record::before,.record::after{content:"";position:absolute;border-radius:50%;background:#1a191c;inset:31%;box-shadow:0 0 0 1px #fff2,0 0 0 5px #131315}
.record::after{inset:48.5%;box-shadow:inset 0 1px 2px #000c,0 0 0 1px #fff4;background:#b2b1b5}
.label{width:36%!important;height:36%!important;animation:spin 22s linear infinite paused}
.playing .label{animation-play-state:running}
@keyframes spin {to{transform:rotate(360deg)}}
.jacket{position:relative;box-shadow:0 12px 28px #0005,3px 1px 6px #0004}
.jacket::after{content:"";position:absolute;inset:0;border-radius:inherit;box-shadow:inset 0 0 0 1px #ffffff26;background:linear-gradient(90deg,#ffffff15,#00000017 1%,#ffffff28 2%,transparent 4%),linear-gradient(135deg,#ffffff0a,transparent 40%)}
</style>
