<script setup lang="ts">
import {ref} from 'vue';
import type {Song} from '../data/normalize';
import {useDownloadsStore} from '../stores/downloads';
import Icon from './Icon.vue';
const props=withDefaults(defineProps<{songs:readonly Song[];label?:string}>(),{label:'下载'});
const downloads=useDownloadsStore();
const busy=ref(false);
async function run(){
  busy.value=true;
  try{await downloads.start(props.songs)}finally{busy.value=false}
}
</script>
<template>
  <button class="action download-action" :disabled="downloads.loading || songs.length===0" @click="run">
    <Icon name="downloads" :size="16"/>{{ busy ? '准备中…' : label }}
  </button>
</template>
