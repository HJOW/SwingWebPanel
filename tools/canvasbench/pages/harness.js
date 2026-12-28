// 페이지의 frame(번호) 함수를 잰다.
// 1) 애니메이션 프레임마다 불러 프레임 간격을 잰다. 2) 한 작업 안에서 여러 번 불러 스크립트 시간을 잰다.
// 3) 부를 때마다 배치 조회로 렌더링을 강제해 디스플레이 리스트까지 포함한 시간을 잰다.
// JRE 6 의 시계는 Windows 에서 약 15.6 ms 단위로 움직이므로 2)와 3)은 묶음 전체의 시간을 횟수로 나눈다.
var benchFrames = %FRAMES%, benchWarm = 100, benchCount = 0, benchBegin = 0, benchLast = 0, benchLongest = 0;
function benchBatch(times, forced) {
  var begin = performance.now();
  for (var i = 0; i < times; i++) {
    frame(benchCount++);
    if (forced) document.body.getBoundingClientRect();
  }
  return (performance.now() - begin) / times;
}
function benchTick() {
  var t = performance.now();
  if (benchCount === benchWarm) { benchBegin = t; benchLongest = 0; }
  if (benchCount > benchWarm && t - benchLast > benchLongest) benchLongest = t - benchLast;
  benchLast = t;
  if (benchCount === benchWarm + benchFrames) {
    var span = t - benchBegin;
    benchBatch(benchFrames, false);
    var script = benchBatch(benchFrames, false);
    benchBatch(50, true);
    var forced = benchBatch(benchFrames, true);
    console.log('canvasbench script_ms=' + script.toFixed(2) + '|script_and_render_ms=' + forced.toFixed(2) + '|interval_ms='
        + (span / benchFrames).toFixed(2) + '|fps=' + (benchFrames * 1000 / span).toFixed(1) + '|longest_interval_ms='
        + benchLongest.toFixed(0));
    return;
  }
  requestAnimationFrame(benchTick);
  frame(benchCount++);
}
