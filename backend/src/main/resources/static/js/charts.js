(function () {
  "use strict";

  const SVG_NS = "http://www.w3.org/2000/svg";
  const COLORS = ["#1f63a4", "#176b43", "#d18b16", "#7b4da1"];

  function element(name, attributes, text) {
    const node = document.createElementNS(SVG_NS, name);
    Object.keys(attributes || {}).forEach(function (key) {
      node.setAttribute(key, attributes[key]);
    });
    if (text !== undefined) node.textContent = text;
    return node;
  }

  function renderGroupedBars(container, categories, series, label, formatValue) {
    container.replaceChildren();
    if (!categories.length || !series.length) {
      const empty = document.createElement("p");
      empty.className = "empty-state";
      empty.textContent = "No chart data is available for this selection.";
      container.appendChild(empty);
      return;
    }

    const legend = document.createElement("div");
    legend.className = "chart-legend";
    series.forEach(function (item, index) {
      const entry = document.createElement("span");
      entry.className = "chart-legend-item";
      const swatch = document.createElement("span");
      swatch.className = "chart-legend-swatch";
      swatch.style.backgroundColor = item.color || COLORS[index % COLORS.length];
      swatch.setAttribute("aria-hidden", "true");
      entry.append(swatch, document.createTextNode(item.label));
      legend.appendChild(entry);
    });
    container.appendChild(legend);

    const groupHeight = Math.max(34, series.length * 22);
    const top = 12;
    const height = top + categories.length * groupHeight + 10;
    const svg = element("svg", {
      viewBox: "0 0 960 " + height,
      role: "img",
      "aria-label": label,
      preserveAspectRatio: "xMinYMin meet"
    });
    const labelX = 0;
    const seriesX = 170;
    const barX = 275;
    const barWidth = 500;
    const valueX = 790;
    const values = [];
    categories.forEach(function (category) {
      series.forEach(function (item) {
        const raw = Number(category.values[item.key]);
        values.push(Number.isFinite(raw) && raw > 0 ? raw : 0);
      });
    });
    const max = Math.max(0, ...values);

    categories.forEach(function (category, categoryIndex) {
      const groupY = top + categoryIndex * groupHeight;
      svg.appendChild(element("text", {
        x: labelX,
        y: groupY + Math.max(15, series.length * 11),
        class: "chart-label"
      }, category.label));
      series.forEach(function (item, seriesIndex) {
        const rawValue = category.values[item.key];
        const value = rawValue === null || rawValue === undefined || rawValue === ""
          ? NaN : Number(rawValue);
        const safeValue = Number.isFinite(value) && value > 0 ? value : 0;
        const y = groupY + seriesIndex * 22;
        svg.appendChild(element("text", {
          x: seriesX,
          y: y + 14,
          class: "chart-label"
        }, item.shortLabel || item.label));
        svg.appendChild(element("rect", {
          x: barX,
          y: y + 3,
          width: barWidth,
          height: 14,
          rx: 2,
          class: "chart-track"
        }));
        const scaledWidth = max === 0 ? 0 : (safeValue / max) * barWidth;
        svg.appendChild(element("rect", {
          x: barX,
          y: y + 3,
          width: scaledWidth.toFixed(2),
          height: 14,
          rx: 2,
          fill: item.color || COLORS[seriesIndex % COLORS.length]
        }));
        svg.appendChild(element("text", {
          x: valueX,
          y: y + 14,
          class: "chart-value"
        }, Number.isFinite(value) ? formatValue(safeValue) : "Not available"));
      });
    });
    container.appendChild(svg);
  }

  window.BankingCharts = { renderGroupedBars: renderGroupedBars };
})();
