//! How much memory the computer has and how much is free now, for the setup and the heap size.

#[derive(Clone, Copy, Default)]
pub struct Memory {
    pub total_mb: u32,
    pub available_mb: u32,
}

impl Memory {
    pub fn used_mb(&self) -> u32 {
        self.total_mb.saturating_sub(self.available_mb)
    }

    /// The heap to give the game. Minecraft 1.8.9 with the client is happy with 2 to 4 GB and gains nothing above
    /// that; it takes what is free now minus room for the rest of the computer, at least 1 GB.
    pub fn recommended_mb(&self) -> u32 {
        if self.total_mb == 0 {
            return 3072;
        }
        let room = self.available_mb.saturating_sub(1536).min(self.total_mb.saturating_sub(2048));
        (room.clamp(1024, 4096) / 256) * 256
    }

    /// Little memory: let the heap start small and grow instead of taking all of it at start
    /// (https://exa.y2k.diy/newsitetmp/jvm-args: -Xms apart from -Xmx only where memory is short).
    pub fn constrained(&self, heap_mb: u32) -> bool {
        self.total_mb != 0 && (self.total_mb < 6144 || self.available_mb < heap_mb + 512)
    }
}

#[cfg(windows)]
pub fn memory() -> Memory {
    #[repr(C)]
    struct MemoryStatusEx {
        length: u32,
        memory_load: u32,
        total_phys: u64,
        avail_phys: u64,
        total_page_file: u64,
        avail_page_file: u64,
        total_virtual: u64,
        avail_virtual: u64,
        avail_extended_virtual: u64,
    }
    #[link(name = "kernel32")]
    unsafe extern "system" {
        fn GlobalMemoryStatusEx(status: *mut MemoryStatusEx) -> i32;
    }
    let mut status = MemoryStatusEx {
        length: std::mem::size_of::<MemoryStatusEx>() as u32,
        memory_load: 0,
        total_phys: 0,
        avail_phys: 0,
        total_page_file: 0,
        avail_page_file: 0,
        total_virtual: 0,
        avail_virtual: 0,
        avail_extended_virtual: 0,
    };
    if unsafe { GlobalMemoryStatusEx(&mut status) } == 0 {
        return Memory::default();
    }
    Memory { total_mb: (status.total_phys >> 20) as u32, available_mb: (status.avail_phys >> 20) as u32 }
}

#[cfg(not(windows))]
pub fn memory() -> Memory {
    let text = std::fs::read_to_string("/proc/meminfo").unwrap_or_default();
    let field = |name: &str| -> u32 {
        text.lines().find(|l| l.starts_with(name))
            .and_then(|l| l.split_whitespace().nth(1)).and_then(|v| v.parse::<u64>().ok())
            .map(|kb| (kb >> 10) as u32).unwrap_or(0)
    };
    Memory { total_mb: field("MemTotal:"), available_mb: field("MemAvailable:") }
}
