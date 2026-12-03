/*
 * Chart.js 공통 설정 (대시보드, 검색 리포트에서 사용)
 * 색: 막대 = 하늘색, 선 = 주황색
 */
const CHART_BLUE = '#66c0f4';
const CHART_BLUE_PALE = '#cfe9fb';  // 집계 중인 최근 연도 막대
const CHART_ORANGE = '#f28c28';

// 큰 수를 만/억 단위로 (서버의 Fmt.korean 과 같은 규칙)
function fmtKo(n) {
	if (n === null || n === undefined) return '-';
	if (n < 10000) return Math.round(n).toLocaleString('ko-KR');
	if (n < 100000000) return trimNum(n / 10000) + '만';
	return trimNum(n / 100000000) + '억';
}

function trimNum(v) {
	return v >= 100 ? Math.round(v).toLocaleString('ko-KR') : (Math.round(v * 10) / 10).toLocaleString('ko-KR');
}

Chart.defaults.font.family = '"Malgun Gothic", sans-serif';
Chart.defaults.maintainAspectRatio = false;

/**
 * 막대(개수) + 선(보유자 중앙값) 혼합 차트
 * incompleteFrom: 연도별 차트에서 이 연도부터는 "집계 중" (연한 막대, 툴팁 표시)
 *   최근 게임은 보유자가 아직 덜 쌓여 수집 기준에 적게 들어오므로 실제 출시가 줄어든 것처럼 보이지 않게 함
 */
function barLineChart(canvasId, labels, bars, barLabel, line, lineLabel, incompleteFrom) {
	const incomplete = label => incompleteFrom !== undefined && Number(label) >= incompleteFrom;
	const barColors = labels.map(l => incomplete(l) ? CHART_BLUE_PALE : CHART_BLUE);
	const datasets = [{ type: 'bar', label: barLabel, data: bars, backgroundColor: barColors, yAxisID: 'y', order: 2 }];
	if (line) {
		datasets.push({
			type: 'line', label: lineLabel, data: line, borderColor: CHART_ORANGE, backgroundColor: CHART_ORANGE,
			yAxisID: 'y2', tension: 0.3, pointRadius: 3, order: 1
		});
	}
	return new Chart(document.getElementById(canvasId), {
		data: { labels: labels, datasets: datasets },
		options: {
			interaction: { mode: 'index', intersect: false },
			scales: {
				y: { beginAtZero: true, title: { display: true, text: barLabel }, ticks: { precision: 0 } },
				y2: line ? {
					beginAtZero: true, position: 'right', grid: { drawOnChartArea: false },
					title: { display: true, text: lineLabel }, ticks: { callback: v => fmtKo(v) }
				} : { display: false }
			},
			plugins: {
				tooltip: {
					callbacks: {
						title: items => items[0].label + (incomplete(items[0].label) ? ' (집계 중)' : ''),
						label: ctx => ctx.dataset.label + ': ' + (ctx.dataset.yAxisID === 'y2' ? fmtKo(ctx.parsed.y) + '명' : ctx.parsed.y + '개')
					}
				}
			}
		}
	});
}

/**
 * 가로 막대 차트 (태그 순위 등)
 */
function hBarChart(canvasId, labels, values, label, unit) {
	return new Chart(document.getElementById(canvasId), {
		type: 'bar',
		data: { labels: labels, datasets: [{ label: label, data: values, backgroundColor: CHART_BLUE }] },
		options: {
			indexAxis: 'y',
			plugins: {
				legend: { display: false },
				tooltip: { callbacks: { label: ctx => label + ': ' + fmtKo(ctx.parsed.x) + (unit || '') } }
			},
			scales: { x: { beginAtZero: true, ticks: { callback: v => fmtKo(v) } } }
		}
	});
}
