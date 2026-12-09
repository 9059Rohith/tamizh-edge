import React, { useState, useEffect } from "react";
import { createRoot } from "react-dom/client";
import {
  AudioLines,
  Box,
  Clock,
  CheckCircle2,
  MapPin,
  RefreshCw,
  ChevronDown,
  UserRound,
  ArrowUpRight,
  Check,
  ChevronRight,
  ArrowRight,
  CalendarClock,
  LogOut,
  Mic,
  Server,
  ShieldCheck,
  X,
  PackageCheck,
} from "lucide-react";
import "@fontsource-variable/manrope";
import "./style.css";
const fmt = (s) =>
  new Date(s).toLocaleTimeString("en-GB", {
    hour: "2-digit",
    minute: "2-digit",
  });
const tabs = ["Dispatch", "Activity", "Models"];
function Logo() {
  return (
    <div className="brand">
      <AudioLines size={42} strokeWidth={3} />
      Tamizh Edge
    </div>
  );
}
function App() {
  const [token, setToken] = useState(sessionStorage.getItem("edge") || ""),
    [error, err] = useState(""),
    [data, set] = useState(null),
    [page, go] = useState(0),
    [filter, choose] = useState("Assigned"),
    [modal, open] = useState(null),
    [pack, model] = useState(null),
    [wait, working] = useState(false),
    [menu, toggle] = useState(false);
  const api = async (url, body) => {
    const r = await fetch("/v1/" + url, {
      method: body ? "POST" : "GET",
      headers: {
        Authorization: "Bearer " + token,
        "Content-Type": "application/json",
      },
      body: body ? JSON.stringify(body) : undefined,
    });
    if (!r.ok) {
      if (r.status === 401) logout();
      throw new Error(
        r.status === 401
          ? "Sign in with the supervisor password."
          : "Request failed · " + r.status,
      );
    }
    return r.json();
  };
  function logout() {
    sessionStorage.removeItem("edge");
    setToken("");
    set(null);
    open(null);
    toggle(false);
  }
  async function refresh() {
    try {
      let d = await api("assignments");
      if (sessionStorage.getItem("edge") === token) {
        set(d);
        err("");
      }
    } catch (e) {
      err(e.message);
    }
  }
  useEffect(() => {
    if (!token) return;
    refresh();
    api("packs/manifest")
      .then(model)
      .catch((e) => err(e.message));
    const id = setInterval(refresh, 5000);
    return () => clearInterval(id);
  }, [token]);
  async function signin(e) {
    e.preventDefault();
    working(true);
    try {
      const d = await api("login", {
        role: "admin",
        password: e.target.password.value,
      });
      sessionStorage.setItem("edge", d.token);
      setToken(d.token);
      err("");
    } catch (e) {
      err(e.message);
    } finally {
      working(false);
    }
  }
  async function deliver() {
    working(true);
    try {
      const r = await api("operations", {
        order: modal.id,
        key: modal.key,
        version: modal.version,
        action: "deliver",
        confirmed: true,
      });
      await refresh();
      open(null);
      if (r.outcome !== "accepted")
        err("Order changed. Refresh and review before trying again.");
    } catch (e) {
      err(e.message);
    } finally {
      working(false);
    }
  }
  if (!token || !data)
    return (
      <main className="gate">
        <form onSubmit={signin}>
          <Logo />
          <h1>Dispatch console</h1>
          <p>Route 07 · Coimbatore</p>
          <label>
            Supervisor password
            <input
              type="password"
              name="password"
              required
              autoComplete="current-password"
            />
          </label>
          <button disabled={wait} className="primary">
            Sign in <ArrowRight size={20} />
          </button>
          {error && <p role="alert">{error}</p>}
        </form>
      </main>
    );
  const all = data.orders
    .slice()
    .sort(
      (a, b) =>
        (a.status === "Delivered") - (b.status === "Delivered") ||
        a.window.localeCompare(b.window),
    );
  const rows = all.filter(
    (o) =>
      filter === "Assigned" ||
      (filter === "Pending"
        ? o.status !== "Delivered"
        : o.status === "Delivered"),
  );
  const logs = data.events;
  const activity = (
    <section>
      <h2>Activity log</h2>
      <div className="panel log">
        {logs.length === 0 && (
          <div>
            <Server size={20} />
            No submitted changes yet
          </div>
        )}
        {logs.slice(0, page === 1 ? 100 : 4).map((e) => (
          <div key={e.key}>
            <time>{fmt(e.time)}</time>
            {e.action === "deliver" ? <PackageCheck /> : <CalendarClock />}
            <span>
              Order #{e.order} ·{" "}
              {e.action === "deliver" ? "Delivery" : "Move to " + e.day} ·{" "}
              {e.outcome}
            </span>
            <small>{e.actor}</small>
          </div>
        ))}
      </div>
    </section>
  );
  return (
    <>
      <header>
        <div className="bar">
          <Logo />
          <nav>
            {tabs.map((t, i) => (
              <button
                key={t}
                className={page === i ? "selected" : ""}
                onClick={() => go(i)}
              >
                {t}
              </button>
            ))}
          </nav>
          <div className="account">
            <i className={error ? "red" : ""} />
            {error ? "Offline" : "Synced now"}
            <button aria-label="Account" onClick={() => toggle(!menu)}>
              <UserRound />
            </button>
            {menu && (
              <button className="dropdown" onClick={logout}>
                <LogOut size={18} />
                Sign out
              </button>
            )}
          </div>
        </div>
      </header>
      <main>
        <div className="row">
          <h1>
            {["Dispatch overview", "Route activity", "Speech models"][page]}
          </h1>
          <button className="refresh" onClick={refresh}>
            <RefreshCw size={21} /> Last sync: {fmt(data.asOf)}
          </button>
        </div>
        {error && <div role="alert">{error}</div>}
        {page === 0 && (
          <>
            <div className="stats">
              {[
                [Box, all.length, "Assigned"],
                [
                  Clock,
                  all.filter((o) => o.status !== "Delivered").length,
                  "Pending",
                ],
                [
                  CheckCircle2,
                  all.filter((o) => o.status === "Delivered").length,
                  "Delivered",
                ],
              ].map(([Icon, n, t]) => (
                <button
                  className={filter === t ? "stat active" : "stat"}
                  key={t}
                  onClick={() => choose(t)}
                >
                  <Icon size={40} />
                  <div>
                    <strong>{n}</strong>
                    {t}
                  </div>
                </button>
              ))}
            </div>
            <section className="route">
              <div className="row">
                <h2>Route 07</h2>
                <div className="loc">
                  <MapPin size={19} />
                  Coimbatore · {rows.length} stops
                </div>
              </div>
              <div className="panel">
                <div className="grid head">
                  <span>Order</span>
                  <span>Recipient</span>
                  <span>Area</span>
                  <span>Status</span>
                </div>
                {rows.map((o) => (
                  <button
                    className="grid"
                    key={o.id}
                    onClick={() => open({ ...o, key: crypto.randomUUID() })}
                  >
                    <b>#{o.id}</b>
                    <span>{o.recipient}</span>
                    <span>{o.area}</span>
                    <span className={"status " + o.status}>
                      <i />
                      {o.status}
                    </span>
                    <ChevronRight size={16} />
                  </button>
                ))}
              </div>
            </section>
            {activity}
          </>
        )}
        {page === 1 && (
          <>
            {activity}
            <h2>Driver feedback</h2>
            <div className="panel log">
              {["helpful", "wrong_words", "wrong_answer"].map((k) => (
                <div key={k}>
                  <Mic />
                  {k.replace("_", " ")}
                  <b>{data.feedback[k] || 0}</b>
                </div>
              ))}
            </div>
          </>
        )}
        {page === 2 && pack && (
          <>
            <p>
              Pack {pack.version} · {(pack.graphBytes / 1e6).toFixed(2)} MB in
              six local graphs
            </p>
            <h2>Recognition &amp; synthesis</h2>
            <div className="panel log">
              {pack.files.slice(0, 6).map((f) => (
                <div key={f.path}>
                  <ShieldCheck />
                  <a href={f.url.split("/resolve/")[0]}>
                    {f.path.split("/").pop()} <ArrowUpRight size={14} />
                  </a>
                  <small>{(f.bytes / 1e6).toFixed(2)} MB</small>
                </div>
              ))}
            </div>
            <p>
              Model files ship with the Android app. Audio stays on the phone.
            </p>
          </>
        )}
      </main>
      {modal && (
        <div className="shade" onClick={() => open(null)}>
          <aside
            role="dialog"
            aria-label="Order details"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="row">
              <h2>Order #{modal.id}</h2>
              <button aria-label="Close" onClick={() => open(null)}>
                <X />
              </button>
            </div>
            <p>
              {modal.recipient} · {modal.area}
            </p>
            <p>
              {modal.day} at {modal.window} · {modal.status}
            </p>
            <p>Route 07 · Version {modal.version}</p>
            {modal.status !== "Delivered" && (
              <button className="primary" disabled={wait} onClick={deliver}>
                Confirm delivery <Check size={20} />
              </button>
            )}
          </aside>
        </div>
      )}
    </>
  );
}
createRoot(document.getElementById("root")).render(<App />);
